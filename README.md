# Spacecraft

Minecraft **1.20.1 / Forge 47.2.0 以降 / Java 17** 向けの実験 Mod。Create や Sable は不要です。

## 試作版を試す

1. [Releases](../../releases/latest) の `spacecraft-1.0.2.jar` をダウンロードします。
2. `mods` フォルダーから旧版を削除し、新しい JAR を入れてゲームを再起動します。
3. チートを有効にしたワールド（マルチプレイでは権限レベル 2 以上）で `/spacecraft physics_test` を実行します。
4. `Rapier OK` と最終位置・シミュレーション時間が表示されれば成功です。エラー時は表示と `latest.log` を確認してください。

テストは独立した仮想空間で箱を床に落とし、結果を数値で確認します。**Minecraft のブロックは動きません。Physics Assembler、接着、描画、地形との衝突、プレイヤー搭乗は未実装です。**

対応を目指す実行環境：Windows x86_64、Linux x86_64、Android arm64（Android 7.0 / API 24 以降を想定）。Android は実機での動作確認が必要です。対応外の環境でもゲームは起動できますが、テストコマンドはエラーになります。

## ビルド

GitHub Actions が Rust / Rapier のプラットフォーム別ライブラリを生成し、Java 17 と ForgeGradle で JAR に含めます。通常の `./gradlew build` は Java 部分をビルドしますが、**ネイティブライブラリは別途配置しない限り含まれません**。配布用には Actions のビルドを使用してください。

設計・調査・実施済みテストと残課題は [開発記録](docs/DEVELOPMENT.md) を参照してください。

## ライセンス

本 Mod は All Rights Reserved です。Rapier および依存クレートのライセンス情報は、生成された JAR 内の `THIRD-PARTY-LICENSES.txt` と `LICENSE-RAPIER-APACHE-2.0.txt` に含まれます。
