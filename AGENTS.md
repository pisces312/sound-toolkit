# Sound Toolkit

- Keep modules usable on the JVM without the Android SDK.
- Run `./gradlew test` for changes. Use `gradlew.bat` on Windows.
- Preserve each module's SPDX identifiers and third-party notices. Check code provenance before moving code across license boundaries.
- Commit reusable code here. Push the library commit before updating the `tools/sound-toolkit` submodule pointer in PiscesPlayer. The player resolves library coordinates through a Gradle included build.
- Keep Android services, native runtime packaging and model download code in the host application. The ONNX module expects the host to provide its platform's ONNX Runtime.
