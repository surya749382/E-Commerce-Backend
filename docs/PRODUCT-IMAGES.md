# Product images: upload from the computer, or use an online link

In the admin panel's **Add product / Edit product** form (React and Angular), the **Image** field
offers two ways to set a product's picture:

1. **Upload image:** pick a JPEG or PNG (up to 5 MB) from your computer. It is uploaded straight
   away, and its link appears in the field and the store preview.
2. **Paste a link** to an online image (`https://...`), as before.

Either way the product ends up with one image URL in `Product.imageUrl`, so product cards, the
product page, cart, orders and the admin lists all show it with no further changes.

---

## 1. How it fits together

```mermaid
sequenceDiagram
    participant A as Admin form
    participant API as Backend
    participant DB as MySQL

    A->>API: POST /api/admin/products/images (multipart "image")
    API->>API: check it's a real JPEG/PNG, turn upright, fit within 1600 px, re-encode as JPEG
    API->>DB: INSERT product_images
    API-->>A: 201 {id: 12, url: "http://localhost:8181/api/products/images/12", width, height}
    Note over A: url goes into the Image field (same field as a pasted link)
    A->>API: POST /api/admin/products/ {..., imageUrl: "http://localhost:8181/api/products/images/12"}
    API->>DB: product.image_url = "/api/products/images/12"
    Note over API,DB: stored without the host, so it survives a move to another address
    participant S as Store page
    S->>API: GET /api/products/... → imageUrl sent as a full URL again
    S->>API: <img src=".../api/products/images/12"> (public, cached for a year)
```

* Uploading happens **before** the product is saved, so it works on "Add product" too.
* **Save waits** while an upload is in progress (the button says "Uploading image...").
* An uploaded image is **never changed**. Uploading again creates a new image with a new id,
  which is why browsers may cache images for a year.

---

## 2. API

| Method & path | Who | Body | Returns |
| ------------- | --- | ---- | ------- |
| `POST /api/admin/products/images` | Admin (`ROLE_ADMIN`) | `multipart/form-data`, field **`image`** | `201 {"id", "url", "width", "height"}` |
| `GET /api/products/images/{id}` | Anyone (public, like all `GET /api/products/**`) | | `image/jpeg`, `Cache-Control: max-age=31536000, public, immutable`; `404` if unknown |

`imageUrl` in `POST /api/admin/products/` and `PUT /api/admin/products/{id}/update` accepts:

| Value | Stored as | Notes |
| ----- | --------- | ----- |
| Our uploaded image, with any host: `http://localhost:8181/api/products/images/12`, `https://api.example.com/api/products/images/12` or `/api/products/images/12` | `/api/products/images/12` | `400 "The uploaded image wasn't found. Please upload it again."` if the id doesn't exist |
| An online link `http(s)://...` | unchanged | At most 255 characters (the column size); longer gives `400 "This image link is too long..."` instead of a database error |
| Empty | `null` | The admin forms always require an image |
| Anything else (`javascript:`, `ftp:`, `/some/path`, text with spaces) | (refused) | `400 "The image must be an uploaded image or a link starting with http:// or https://"` |

In every response (products, cart items, orders...), a stored `/api/products/images/12` is sent as a
**full URL** built from the address the request came in on (`PublicUrlSerializer`). Behind a reverse
proxy or load balancer, set `server.forward-headers-strategy=framework` so the public address is used.

Upload errors (`400 {"message", "status": false}`):

| Situation | Message |
| --------- | ------- |
| No file | `Please choose an image to upload` |
| Not a JPEG or PNG (checked by decoding, not by file name) | `Please upload a JPEG or PNG image` |
| Damaged file or CMYK JPEG | `This image couldn't be read. Please save it as a standard JPEG or PNG and try again.` |
| Shorter side under 200 px | `This image is too small. Please use one at least 200 x 200 pixels.` |
| Over 5 MB | `413 This file is too large. Please choose one under 5 MB.` |
| Customer account | `403`; no token: `401` |

---

## 3. What happens to an uploaded image (`ProductImageProcessor`)

1. **Decode** as JPEG or PNG. Images over 60 megapixels are refused before decoding.
2. **Turn upright** from the EXIF orientation (phone photos).
3. **Fit within 1600 × 1600**, keeping the shape. Images are never enlarged or cropped; the store's
   cards crop to their own 4:5 frame, as they do for online images.
4. **Re-encode as JPEG** (quality 0.85, typically 50–300 KB). Camera metadata such as GPS location
   is dropped, and transparent PNG areas become white.

Steps 1, 2 and 4 are shared with profile photos (`ImageTools`, see [PROFILE.md](PROFILE.md)).

### Storage and clean-up

* Table **`product_images`**: `id`, `data` (`MEDIUMBLOB`), `content_type`, `width`, `height`,
  `created_at`. Created automatically on start-up (`ddl-auto=update`).
* Products refer to an image only through `product.image_url = "/api/products/images/{id}"`.
* **Clean-up** (`ProductImageService.deleteUnusedImages`) runs 5 minutes after start-up and then
  every 6 hours. It deletes images **older than a day that no product uses**: uploads from a form
  that was never saved, and images replaced by a newer upload or an online link. The one-day grace
  keeps an image safe while its form is still open.

---

## 4. Frontends

### React (`e-commerce/src/admin`)

| File | Change |
| ---- | ------ |
| `adminApi.js` | `uploadProductImage(file)` → `{ id, url, width, height }` |
| `pages/ProductForm.jsx` | `ImageUploadButton` (checks type and size, uploads, puts `url` in the Image field); "Upload image · or · paste a link" layout; Save waits for uploads |
| `pages/ProductForm.test.jsx` | Tests (see below) |

### Angular (`e-commerce-angular/src/app/admin`)

| File | Change |
| ---- | ------ |
| `admin-api.service.ts` | `uploadProductImage(file)` |
| `admin.models.ts` | `UploadedProductImage`; comment on `ProductRequest.imageUrl` |
| `components/image-upload-button/image-upload-button.{ts,html}` | The upload button: `[(uploading)]` model, `(uploaded)` emits the url, toasts for errors |
| `pages/product-form/product-form.{ts,html}` | Uses the button next to the link field; Save disabled while uploading |
| `admin-styles.scss` | `.admin-image-source`, `.admin-image-source-or` (layout of button, "or", link field) |

---

## 5. Testing

* **Backend:** `./mvnw test -Dtest=ProductImageProcessorTest,ProductImageServiceTest,PublicUrlSerializerTest`
  covers resizing big images and portraits to fit 1600 px, never enlarging, rejecting tiny files
  and non-images, the `imageUrl` rules in the table above, clean-up deleting only old unused
  images, and the full-URL output in product JSON.
* **React:** `ProductForm.test.jsx` covers both options shown, an upload filling the field and
  preview (sent as real multipart), a pasted link still working, wrong type or size refused
  without uploading, and the backend's error message shown with the field left alone. See
  [AUTHENTICATION.md §10](AUTHENTICATION.md#10-testing) for the command.
* **Angular:** `ng build` type-checks the templates. The upload button and API call were also run
  outside the repo against `HttpTestingController` (same scenarios as React).
* **Manually:** as an admin, open **Products → Add product**, click **Upload image** and pick a
  photo. The preview shows it, and the field holds a link like
  `http://localhost:8181/api/products/images/1`. Save, then open the product in the store. Also
  try pasting an online link instead, and switching an existing product between the two.
