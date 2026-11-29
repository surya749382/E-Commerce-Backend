# Edit profile and passport-size profile photo

Signed-in users can edit their name and mobile number and upload a passport-size photo
(35 × 45 mm). The photo appears in the header avatar and on the profile page of both stores
(React `e-commerce` and Angular `e-commerce-angular`).

---

## 1. API

All endpoints need an access token (`Authorization: Bearer ...`, see [AUTHENTICATION.md](AUTHENTICATION.md)).

| Method & path | Body | Returns |
| ------------- | ---- | ------- |
| `GET /api/users/profile` | | The user, now including `photoUpdatedAt` |
| `PUT /api/users/profile` | JSON `{ "firstName", "lastName", "mobile" }` | The updated user |
| `PUT /api/users/profile/photo` | `multipart/form-data`, field **`photo`** (JPEG or PNG, ≤ 5 MB) | The user with a new `photoUpdatedAt` |
| `GET /api/users/profile/photo` | | `image/jpeg` (350 × 450), or `404` if there is no photo |
| `DELETE /api/users/profile/photo` | | The user with `photoUpdatedAt: null` |

* **`photoUpdatedAt`** (ISO date-time or `null`) says whether there is a photo, and changes on
  every upload, so clients use it as the photo's version/cache key.
* The **email can't be changed**. It is the sign-in name and is inside every access token.
* Each user can only read and change **their own** photo. There is no endpoint to read
  someone else's.
* The photo response is sent with `Cache-Control: no-store, private`, because it is a personal photo.

Validation errors are `400 {"message": "...", "status": false}`:

| Situation | Message |
| --------- | ------- |
| Empty first name | `First name is required` |
| Name longer than 50 characters | `Names can be at most 50 characters` |
| Mobile not 10–15 digits (an optional leading `+` is allowed; spaces, dashes and brackets are removed) | `Please enter a valid mobile number (10 to 15 digits)` |
| No file | `Please choose a photo to upload` |
| Not a JPEG or PNG (checked by decoding the image, not by the file name) | `Please upload a JPEG or PNG photo` |
| Damaged file, or a CMYK JPEG | `This photo couldn't be read. Please save it as a standard JPEG or PNG and try again.` |
| Smaller than 210 × 270 after cropping | `This photo is too small. Please use one at least 350 x 450 pixels.` |
| Over 5 MB (checked before upload too) | `400 This photo is too large...`, or `413 This file is too large. Please choose one under 5 MB.` when the server's upload limit stops it first |

---

## 2. What happens to an uploaded photo (`service/PassportPhoto.java`)

Decoding, EXIF orientation, scaling and JPEG encoding live in `service/ImageTools.java`, which
product image uploads use too (see [PRODUCT-IMAGES.md](PRODUCT-IMAGES.md)).

1. **Decode** it with Java ImageIO. Only JPEG and PNG are accepted. Images over 60 megapixels are
   refused before decoding, so a small file can't claim a huge image.
2. **Shrink** big camera photos in halving steps (keeping at least 900 px on the short side), so
   the next steps are cheap.
3. **Turn it upright** using the JPEG's EXIF orientation. Phones often store portraits sideways
   with a "rotate 90°" flag. Browsers apply that flag when showing the image, but Java doesn't.
4. **Crop the middle to 7:9**, the 35 × 45 mm passport ratio. The frontends' preview crops the
   same way (`object-fit: cover`), so what the user sees before saving matches the result.
5. **Scale to 350 × 450** (10 px per mm) and **save as a new JPEG** (quality 0.9, about
   20–60 KB). Re-encoding drops the camera's EXIF data, such as GPS location and device.
   Transparent PNG areas become white.

### Storage

* Table **`user_photos`**: `user_id` (primary key, same as `user.user_id`), `data` (`MEDIUMBLOB`),
  `content_type`, `updated_at`. It is kept apart from `user` so orders, reviews and admin lists
  don't load images.
* Column **`user.photo_updated_at`**.
* Both are created automatically on start-up (`spring.jpa.hibernate.ddl-auto=update`).

### Upload size

Spring's default limit is 1 MB, too small for phone photos. `ECommerceApplication` sets the
defaults to `spring.servlet.multipart.max-file-size=5MB` and `max-request-size=6MB`; you can
override them in `application.properties`. The frontends also check the size before uploading,
so the user gets a clear message without sending the file.

---

## 3. Frontends

**Why the photo is downloaded as a blob:** an `<img src>` request can't carry the access token,
and the photo is private. So each store downloads `GET /api/users/profile/photo` with the token
and shows it through a `blob:` URL. It downloads each version (`photoUpdatedAt`) once, shares it
between the header and the profile page, and releases the old URL when the photo changes or the
user signs out (including the 10-minute idle sign-out).

### React (`e-commerce/src`)

| File | Role |
| ---- | ---- |
| `customer/components/Profile/useProfilePhoto.js` | `useProfilePhoto(user)` returns the photo's blob URL (or `null`); one shared download per version; released on sign-out |
| `customer/components/Profile/EditProfileDialog.jsx` | MUI dialog: 7:9 photo frame with Upload/Change/Remove, first name, last name, mobile; email read-only. Save sends the details first, then the photo. |
| `customer/components/Profile/Profile.jsx` | Shows the photo (passport-shaped) and an **Edit profile** button |
| `customer/components/navigation/Navigation.jsx` | Header avatar and account-menu header show the photo (initial when there is none) |
| `redux/Auth/Action.js` | `updateProfile`, `uploadProfilePhoto`, `removeProfilePhoto`; each updates `auth.user`, so the header changes immediately |
| `customer/components/Profile/profile.test.jsx` | Tests (see below) |

### Angular (`e-commerce-angular/src/app`)

| File | Role |
| ---- | ---- |
| `core/services/profile.service.ts` | `updateProfile`, `uploadPhoto`, `removePhoto` (update `AuthService.user`); `photoUrl` signal with the blob URL |
| `components/profile/profile-photo-upload/` | 7:9 frame, file choice and checks, Upload/Change/Remove; emits the choice |
| `components/profile/profile-edit-form/` | Reactive form plus photo; saves and shows a toast |
| `pages/profile/profile-page.*` | Shows the photo and an **Edit profile** button that opens the form in a `p-dialog` |
| `components/layout/navigation/navigation.*` | Header `p-avatar` shows the photo (`object-fit: cover`) |
| `core/models.ts` | `User.photoUpdatedAt`, `UpdateProfileRequest` |

---

## 4. Testing

* **Backend:** `./mvnw test -Dtest=PassportPhotoTest,UpdateProfileTest`. These cover the 350 × 450
  output, cropping the middle, white background for transparent PNGs, all 8 EXIF orientations in
  both byte orders, a sideways phone photo turned upright, rejecting non-images, GIFs, truncated
  and tiny files and files over 5 MB, and the name/mobile rules.
* **React:** `profile.test.jsx` covers one shared download, releasing old URLs and releasing on
  sign-out, the upload being sent as real multipart (not turned into JSON), the dialog saving
  details then photo, and rejecting wrong types and big files before uploading. Run it with the
  command in AUTHENTICATION.md §10, using the path `src/customer/components/Profile`.
* **Manually:** sign in, open **Profile → Edit profile**, choose a phone portrait, save. The
  header avatar changes at once. Reload: the photo is still there. Sign out: the avatar shows the
  **Sign in** button and the photo is gone from memory.
