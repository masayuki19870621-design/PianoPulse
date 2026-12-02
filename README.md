# PianoPulse 🎹

ピアノの鍵盤を使った独立Androidリズムゲーム。

## v1.3.0：HOLD・SLIDE・同時押し（Phase B）

- 3曲目「Neon Keys」に長押し（HOLD）と鍵盤をなぞるスライド（SLIDE）の体験譜面を追加
- 指IDで複数指を追跡し、同時押しを独立して採点
- HOLD/SLIDEの帯を終了まで描画。指を止めただけでは途中MISSにならない
- 長押し/スライドは終了時に採点。途中で離すとMISS
- 既存2曲、音声・動画取り込み曲は従来のタップ譜面を維持。**取り込み曲からHOLD/SLIDEを自動生成する機能は未対応**
- [Phase B実装内容・操作確認事項](docs/PHASE_B_REPORT.md)

## v1.2.0：Mist Sonata 演奏画面（Phase A）

- 独自デザインの月光・霧の背景、奥行きレーン、柔らかなノーツと打鍵エフェクト
- 白鍵7・黒鍵5のタッチ領域を維持し、12音に対応
- 演奏設定：ノーツ速度70～180%（描画のみ）、打鍵エフェクト4段階、背景の暗さ10～70%、判定補正±150ms
- 収録3曲、フリー演奏、ファイルからの自動譜面生成を維持
- **未実装**：新しいHOLD/SLIDE判定、動画の背景表示、多声楽器からの正確な完全採譜

詳細: [Phase A実装レポート](docs/PHASE_A_REPORT.md)

## v1.1.0：取り込み・音階解析（試作）

端末の音声ファイル（MP3, WAV, M4A等）や音声入り動画ファイル（MP4等）を読み込み、**リズムの位置と主な音の高さ**を端末内で解析し、降ってくるピアノ鍵盤のノーツに変換します。

- ファイルから自動譜面生成（Androidファイル選択画面）
- MediaExtractor / MediaCodecで動画内の音声トラックを解析
- 短時間FFTで音高（推定MIDIノート C3〜B5）と音の立ち上がりを抽出
- 音階を12鍵（C4〜B4、白鍵＋黒鍵）へオクターブ変換
- 元の曲を再生しながらタイミングに合わせて鍵盤を叩く
- 判定 PERFECT / GREAT / GOOD、コンボ、自己ベスト
- 既存の3曲「きらきら星」「よろこびの歌」「Neon Keys」とフリー演奏は継続
- すべてローカル処理。ネットワーク接続・アップロードなし

**精度の限界:** この版は「主な音高を1音ずつ」推定する簡易音声解析です。多重楽器、ドラム、和音の同時演奏、ボーカルを含む曲の完全な採譜はできず、音程やタイミングに誤りが出ることがあります。画面録画は音声を利用しますが、背景動画表示は未実装です。音声なし動画、DRM保護、端末非対応のコーデックは読み込めません。ファイルは最大512MB、解析対象の先頭12分までです。

## ビルド

JDK 17、Python 3、zip、Android SDK Platform 35 / Build Tools 35.0.0 が必要です。

```sh
bash test.sh
ANDROID_HOME=/path/to/android-sdk bash build.sh
```

出力: `build/PianoPulse-v1.3.0.apk`（Android 6.0以上）。
GitHub Actionsの「Build PianoPulse APK」でもテストとAPKビルドが行われ、APKがartifactとして添付されます。

注意: APKはテスト用署名です。署名鍵を毎回生成すると既存版に上書きインストールできないため、その場合は旧版のデータをバックアップ後にアンインストールしてからインストールしてください。正式な固定署名鍵はGitHub Secrets等の安全な方法で別途管理が必要です。

## ソース構成

- `app/src/main/java/jp/pianopulse/MainActivity.java` — UI、ファイル選択・コピー、解析のバックグラウンド実行、再生同期
- `app/src/main/java/jp/pianopulse/AudioPitchAnalyzer.java` — 音声デコード・FFT・音高/リズム検出
- `app/src/main/java/jp/pianopulse/Chart.java` — プリセット譜面・自動生成譜面・判定
- `tests/ChartTest.java` — 譜面・採点・鍵盤マッピングの回帰テスト

Rhythm Flowの非公開ソースを公開リポジトリへ移植せず、PianoPulse用の独立コードとして実装しています。

## 次期演奏デザイン v2.0（設計中・未実装）

DEEMO IIの演奏感から着想を得た、オリジナルのピアノ鍵盤リズムゲームとして画面・ノーツ・音声解析を再設計しています。現在のアプリ本体はv1.1.0のままです。

- [演奏画面・操作・解析の設計書](docs/DESIGN_V2.md)
- [背景・ノーツ・音源の必要素材一覧](docs/ASSET_SPEC_V2.md)
- [実装順序・試験計画](docs/IMPLEMENTATION_PLAN_V2.md)

- [Phase A演奏画面刷新の実装・確認項目](docs/PHASE_A_REPORT.md)
