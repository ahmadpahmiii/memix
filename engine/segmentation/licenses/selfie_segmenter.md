# MediaPipe selfie segmenter model (bundled, P4-13a)

- **File:** `engine/segmentation/src/androidMain/resources/memix/selfie_segmenter.tflite`, 249,537 bytes, SHA-256 `191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b`.
- **Source:** https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/latest/selfie_segmenter.tflite (downloaded 10 Dec 2026), the general model of Google's MediaPipe Selfie Segmentation (256 x 256 input, one 256 x 256 person mask).
- **License:** Apache License 2.0, as stated on the model card "Model Card MediaPipe Selfie Segmentation" (https://storage.googleapis.com/mediapipe-assets/Model%20Card%20MediaPipe%20Selfie%20Segmentation.pdf, "Licensed under Apache License, Version 2.0"). The runtime, `com.google.mediapipe:tasks-vision:0.10.35`, is Apache-2.0 too (its POM). Apache-2.0 allows redistribution in the app; keep this notice and the attribution in the app's open-source licenses screen when P5 builds it.
- **Credit:** The MediaPipe Authors (Google).
- **Update:** a new model file changes `CutOutVideoCatalog.MODEL_VERSION`, so cached masks made with the old one are not read.
