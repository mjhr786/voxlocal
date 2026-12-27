# Third-party notices

The VoxLocal application is MIT. See `LICENSE`. That grant does not cover model weights. The speech file and the language-model file keep the licenses named on their cards. Both cards fetched for this app are Apache-2.0. Those files are downloaded onto the phone. They are not in this repository.

| Component | License | Role |
| --- | --- | --- |
| AndroidX, including Compose, Navigation, Lifecycle, DataStore, Room, WorkManager, and Activity | Apache-2.0 | App libraries |
| OkHttp | Apache-2.0 | Model download |
| kotlinx.coroutines | Apache-2.0 | Background work |
| transcribe.cpp and the ggml tree inside that pin | MIT | On-device speech |
| llama.cpp 1.2.0 and the ggml tree inside that pin | MIT | On-device text cleanup |
| Robolectric | MIT | Unit tests only. It is not in the app. |

Android Gradle Plugin is a build tool under Apache-2.0. It is not in the app.
