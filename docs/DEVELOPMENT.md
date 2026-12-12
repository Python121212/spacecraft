# Spacecraft 開発・調査記録

## 目標と方針

- Minecraft 1.20.1 / Forge 向け、Create や Sable に依存しない Mod。
- 将来の目標は、Physics Assembler でブロック構造物をひとまとめの物理オブジェクトとして扱うこと。
- 接着剤は後回し。Assembler の設置・レバー UI・物理化・解除も、今回の試作にはまだ含まれない。

## これまで実施したこと

1. Forge 47.2.0 / Java 17 の最小 Mod を作成し、GitHub Actions で JAR をビルド・リリースする構成を作成。
2. 起動時の ResourcePackInfo 警告への対策として `pack.mcmeta`（Minecraft 1.20.1 の pack format 15）を追加。
3. 参考資料を調査。Create Aeronautics の Physics Assembler は面に設置し、レバーで物理化・解除する。接着された複数のブロックを扱う機能もあるが、本 Mod は独立実装を目指す。
4. 提供された Sable 2.0.6 アーカイブを調査。Sable は NeoForge 1.21.1 用で、このプロジェクトの Forge 1.20.1 に直接組み込めない。Sable のライセンスと Rapier 自体のライセンスは異なる。
5. Sable のコードやバイナリを使わず、Rapier 0.22.0 を Rust と JNI を通じて呼び出す。仮想空間で箱を落として床に止まるか確認する `/spacecraft physics_test` を追加。
6. 1.0.3 では `/spacecraft physics_box` で見える石の箱を生成。サーバーの Rapier が落下を計算し、エンティティの座標と姿勢をクライアントに送信する。箱は各自の独立した物理世界を持ち、地形は生成時に周囲 7×7 列の最上面の形状をコピーする。

## 計測・テスト

- テスト条件：重力 -9.81、初期中心高さ 3.0、箱の半高 0.5、床の上面 y=0、1/60 秒 × 180 ステップ（仮想時間 3 秒）。
- 検証：初期に落下し、床を大きく突き抜けず、およそ中心 y=0.5 に停止するか。これは独立した物理シミュレーションであり、Minecraft 世界との衝突テストではない。
- コマンドはロード時間と 180 ステップ分の実行時間をミリ秒で表示・ログ記録する。初回のロードにはライブラリ展開・読み込み時間を含み、2 回目以降は通常小さくなる。実行環境により数値は変わる。
- GitHub Actions：Linux / Windows で JNI の落下テストを実行、Android arm64 はクロスコンパイルと ELF の機種・依存先を検証。Android 上での実行は GitHub Actions では行わない。
- ユーザー提供の Android 画面（旧版 1.0.2 の `/spacecraft physics_test`）では `Rapier OK`、最終 y=0.499、最小 y=0.466、速度 0.000、180 ステップ、計算 1.54 ms、読み込み 108.89 ms と表示された。1 回の簡易テストであり、実際の地形・大量の物体・継続使用の性能を示す値ではない。
- 1.0.3 の箱の JNI 落下・着地とクローズ済みハンドルの拒否を Windows / Linux で Actions により検証する。Android arm64 はクロスコンパイルと ELF 確認のみ。Minecraft 上での表示、実機での箱の着地、マルチプレイは未確認。

## 既知の制限と今後

- Android のライブラリ読み込みはランチャー・CPU・Android バージョンや環境に左右される。Linux 用 ARM64 ライブラリと Android 用は互換とは限らず、Sable の旧版では `libm.so.6` の読み込み失敗例がある。
- ネイティブ対象は Windows x86_64、Linux x86_64、Android arm64 のみ。macOS・32 ビット・PC の ARM64 などは未対応。
- 見える箱の当たり判定は地形の生成時スナップショットのみ。地形変更、周囲の範囲外、張り出し・洞窟、箱同士、プレイヤーとの衝突は未対応。生成位置が塞がっている場合や近くに地面がない場合はエラーになる。
- エンティティがチャンクからアンロードされると物理状態は解放され、読み込み後はその位置で静止した新しい箱になる。速度と回転は保存しない。上限は同時 64 個。通常のブロックを削除・変換することはない。
- Physics Assembler、構造物の描画、地形との動的衝突、完全な保存・復元、乗車、マルチプレイなどの実装と検証が必要。
- Android や各プラットフォームのロード成功と長時間安定性の確認が必要。エラーやクラッシュ発生時は `latest.log` / クラッシュログを確認する。

## 参考資料

- [Rapier 公式](https://rapier.rs/docs/)
- [Sable の Android 読み込み失敗報告（旧版）](https://github.com/ryanhcode/sable/issues/112)
- [Physics Assembler の説明](https://createaeronautics.miraheze.org/wiki/Physics_Assembler)
- [紹介動画](https://www.youtube.com/watch?v=PHzuKFBk9SA)（字幕と説明欄を参照）
