# MediaPipe BlazeFace short-range model (bundled, L-30)

- **File:** `engine/segmentation/src/androidMain/resources/memix/blaze_face_short_range.tflite`, 229,746 bytes, SHA-256 `b4578f35940bf5a1a655214a1cce5cab13eba73c1297cd78e1a04c2380b0152f`.
- **Source:** https://storage.googleapis.com/mediapipe-models/face_detector/blaze_face_short_range/float16/latest/blaze_face_short_range.tflite (downloaded 27 Dec 2026), the face detector Google's MediaPipe uses for pictures taken within about two meters (128 x 128 input, boxes and six points per face; Memix reads the boxes only).
- **License:** Apache License 2.0, as stated on the model card (https://storage.googleapis.com/mediapipe-assets/MediaPipe%20BlazeFace%20Model%20Card%20(Short%20Range).pdf, "LICENSED UNDER Apache License, Version 2.0"). The runtime is the one the person mask already uses, `com.google.mediapipe:tasks-vision:0.10.35`, Apache-2.0. The app's Licenses screen lists it (`androidApp/license-config/bundled-notices.json`).
- **Credit:** The MediaPipe Authors (Google).
- **What it is for:** it says where a face is, not whose. Nothing about a face is stored or sent.
