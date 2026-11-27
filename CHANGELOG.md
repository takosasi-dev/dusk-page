# Changelog

形式は [Keep a Changelog](https://keepachangelog.com/ja/1.1.0/) に合わせています。

## [Unreleased]

### Changed
- 画面を Material 3 Expressive で作り直した(大きな見出し、まとまったリスト、気分の色のカレンダー)。material3 は 1.5.0-alpha12

### Added
- 画面を PC の上で画像にするテスト(`gradlew testDebugUnitTest -Pshots`。Roborazzi と Robolectric)
- 記録の作成・編集・削除(日付・題・本文・気分・タグ・写真)
- 気分の 5 段階のアイコン、カレンダー、検索(言葉・タグ・気分)
- 書く事に迷ったときの質問(30 問)
- 連続して書いた日数、月の気分のグラフ、タグ別の傾向、年間のふりかえり
- zip への書き出し・取り込み(AES-256 のパスワード)、自動バックアップ
- 書くことを促す通知、ホーム画面のウィジェットとショートカット
- アプリロック(端末の認証)、画面の内容をスクリーンショットに写さない設定
- 本文の字の大きさ・行間、テーマの色、ダークモード

実機ではまだ確かめていません。
