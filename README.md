# PianoPulse

Android向けのオフライン・ピアノリズムゲーム。白鍵と黒鍵を合わせた12鍵で、落ちてくるノーツに合わせて演奏します。以前のリズムゲームのファイルや素材に依存しません。

- 3曲を収録。きらきら星、よろこびの歌、黒鍵・和音入りのオリジナル譜面 Neon Keys
- フリー演奏、採点、コンボ、曲ごとの自己ベスト、判定タイミング調整
- 一時停止と再開。広告、通信、アカウントは不要
- 初版は収録曲で遊ぶ構成。音源・動画の取り込みには非対応

## Build

JDK 17以上、Python 3、zip、Android SDK Platform 35、Android Build Tools 35.0.0が必要です。

```sh
./test.sh
ANDROID_HOME=/path/to/android-sdk ./build.sh
```

出力: `build/PianoPulse-v1.0.0.apk`（Android 6.0以上）。ピアノ音源はビルド時に合成します。
個人向けの確認APKはテスト用鍵で署名します。ローカルで同じ鍵を保持すれば次回も更新インストールできます。配布用の署名鍵を利用する場合は、`PIANOPULSE_KEYSTORE`、`PIANOPULSE_STOREPASS`、`PIANOPULSE_KEYPASS` を設定してください（鍵の別名: pianopulse）。秘密鍵はリポジトリに含めません。
