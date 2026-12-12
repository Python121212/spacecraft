# Spacecraft

Minecraft **1.20.1 / Forge 47.2.0 以降 / Java 17** 向けの実験 Mod。Create や Sable は不要です。

## 試作版を試す

1. [Releases](../../releases/latest) の `spacecraft-1.0.3.jar` をダウンロードします。
2. `mods` フォルダーから旧版を削除し、新しい JAR を入れてゲームを再起動します。
3. チートを有効にしたワールド（マルチプレイでは権限レベル 2 以上）の平らで開けた場所で以下のコマンドを実行します。

```text
/spacecraft physics_box
```

プレイヤーの東側（X がプラス方向）に石の箱が空中から出現して落下し、近くの地面に着地する試作です。ブロックではなく描画されたエンティティです。取り除くには次を実行します。

```text
/kill @e[type=spacecraft:physics_box]
```

従来の `/spacecraft physics_test` は引き続き、独立した Rapier 仮想空間での落下テストを数値表示します。

### 重要な制限

- **Physics Assembler、接着、実際のブロックの物理化、殴る操作、プレイヤーとの衝突・搭乗は未実装です。**
- 箱ごとに、生成時点で周囲 7×7 列の最上面だけを地形の当たり判定としてコピーします。トンネル・張り出し・周辺外の地形・生成後の地形変更には対応しません。テストは平らな場所で行ってください。
- 箱は Minecraft の通常のブロック・エンティティとは衝突しません。箱同士も相互作用しません。各箱の Rapier 世界は独立しています。
- チャンクの再読み込み後は、現在位置から静止状態で物理演算を再開します。速度・回転の永続化は未実装です。最大 64 個まで、またワールド外に落ちると削除されます。
- Windows x86_64、Linux x86_64、Android arm64（Android 7.0 / API 24 以降を想定）のネイティブライブラリを含みます。Android の新しい箱の描画・操作・落下は実機未確認です。

## ビルド

GitHub Actions が Rust / Rapier のプラットフォーム別ライブラリを生成し、Java 17 と ForgeGradle で JAR に含めます。通常の `./gradlew build` は Java 部分をビルドしますが、**ネイティブライブラリは別途配置しない限り含まれません**。配布用には Actions のビルドを使用してください。

設計・調査・実施済みテストと残課題は [開発記録](docs/DEVELOPMENT.md) を参照してください。

## ライセンス

本 Mod は All Rights Reserved です。Rapier および依存クレートのライセンス情報は、生成された JAR 内の `THIRD-PARTY-LICENSES.txt` と `LICENSE-RAPIER-APACHE-2.0.txt` に含まれます。
