# 使っているライブラリ

版は `gradle/libs.versions.toml` にあります。

| 名前 | 版 | ライセンス |
|---|---|---|
| Kotlin(標準ライブラリ) | 2.0.21 | Apache-2.0 |
| kotlinx.coroutines | 1.9.0 | Apache-2.0 |
| AndroidX Core KTX | 1.13.1 | Apache-2.0 |
| AndroidX Lifecycle(runtime / viewmodel) | 2.8.6 | Apache-2.0 |
| AndroidX Activity Compose | 1.9.2 | Apache-2.0 |
| Jetpack Compose(UI / Material Icons Extended。BOM 2024.10.00) | BOM 2024.10.00 | Apache-2.0 |
| Compose Material 3(Expressive の部品のため) | 1.5.0-alpha12 | Apache-2.0 |
| AndroidX Navigation Compose | 2.8.2 | Apache-2.0 |
| AndroidX Room | 2.6.1 | Apache-2.0 |
| AndroidX DataStore Preferences | 1.1.1 | Apache-2.0 |
| AndroidX Glance(appwidget / material3) | 1.1.0 | Apache-2.0 |
| Zip4j | 2.11.5 | Apache-2.0 |
| desugar_jdk_libs(com.android.tools:desugar_jdk_libs。Android 7.x で java.time などを使うための、OpenJDK 由来の写し) | 2.1.5 | GPL-2.0 with Classpath Exception |

テストにだけ使う物(APK には入りません)。

| 名前 | 版 | ライセンス |
|---|---|---|
| JUnit 4 | 4.13.2 | EPL-1.0 |
| kotlin-test | 2.0.21 | Apache-2.0 |
| kotlinx-coroutines-test | 1.9.0 | Apache-2.0 |
| Compose UI Test(ui-test-junit4。BOM 2024.10.00) | BOM 2024.10.00 | Apache-2.0 |
| Robolectric | 4.14.1 | MIT |
| Roborazzi(roborazzi / roborazzi-compose) | 1.32.2 | Apache-2.0 |

画像・音・フォントは同梱していません。アイコンは、このリポジトリの中のベクター(XML)だけです。
