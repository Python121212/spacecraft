# Spacecraft

Minecraft **1.20.1** / **Forge 47.2.0 以降**向けの、機能を追加しない最小構成の Mod です。Mod ID は `spacecraft` です。

## インストール

[Releases](../../releases/latest) から `spacecraft-1.0.1.jar` をダウンロードし、Forge 1.20.1 の `mods` フォルダーに配置してください。

## ビルド

Java 17 が必要です。

```sh
./gradlew build
```

Windows では `gradlew.bat build` を実行します。再難読化済み JAR は `build/libs/spacecraft-1.0.1.jar` に出力されます。開発用クライアントは `./gradlew runClient` で起動できます。

## GitHub Actions

プルリクエストと main への push、手動実行時にビルドします。main 上での成功時のみ、コミットごとの `build-<コミットの先頭12桁>` タグと GitHub Release を作成して JAR を添付します。同じコミットの再実行ではアセットを更新します。Actions がリリースを作成するには、リポジトリ設定で `GITHUB_TOKEN` の contents 書き込みが許可されている必要があります。
