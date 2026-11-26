# PC Tycoon 2 日本語化MOD（非公式）

Steam 版 [PC Tycoon 2](https://store.steampowered.com/app/2832320/) に「日本語」を追加する、非公式・無料の日本語化MODです。\
英語など元の15言語はそのまま残り、言語の一覧の一番最後に「日本語」が増えます。

*Unofficial Japanese localization mod for PC Tycoon 2 — [English](#english)*

## 特徴

- 日本語を**追加**する方式。元の言語はどれも消さない
- ゲームの言語ファイルをすべて翻訳：UI 900項目・トレーニング 35項目・レビュー 200件（CPU・GPU などの用語は英語のまま）
- 書き換えるのは `data.unity3d` だけ。元のファイルは `data.unity3d.bak` に残る
- 書き込む前に中身を確認し、合わないバージョンでは何も書き換えずに止まる
- フォントはゲームに入っているものをそのまま使う

## 必要なもの

- Windows
- Steam 版 PC Tycoon 2
- JDK 11 以上（JRE ではなく JDK。[Eclipse Temurin](https://adoptium.net/) など）

## 入れ方

1. [Releases](../../releases/latest) から `PCTycoon2_JA.zip` をダウンロードして展開
2. ゲームを閉じる
3. `JA_install.bat` をダブルクリック
   - ゲームが見つからない時は、ゲームのフォルダを `JA_install.bat` にドラッグ＆ドロップ
4. ゲームの設定の言語で、一番最後の「日本語」を選ぶ

> [!NOTE]
> 初回起動の言語選択には日本語は出ません。いったん英語などを選んでから、設定で切り替えてください。

## 戻し方

1. **先にゲームの設定で、言語を日本語以外に変える**
2. ゲームを閉じて `JA_uninstall.bat` をダブルクリック（`data.unity3d.bak` から元に戻す）

> [!WARNING]
> 日本語を選んだまま元に戻すと、ゲームが正しく動かなくなります。
>
> `JA_uninstall.bat` は、言語が日本語のままなのを見つけると止まります。

## ゲームが更新されたら

Steam の更新や「ゲームファイルの整合性を確認」で `data.unity3d` が元に戻ると、日本語も消えます。\
日本語を選んだままだと動かないので、**起動する前に**もう一回 `JA_install.bat` を実行してください。\
「このバージョンには未対応」と出た時は、MOD の更新を待ってください。

## 訳を直す

`ja_ui.json`・`ja_training.json`・`ja_reviews.json` を書き換えて、もう一回 `JA_install.bat` を実行すると反映されます。\
誤訳や表示の崩れは [Issues](../../issues) へどうぞ。

## 仕組み

`PC Tycoon 2_Data` フォルダの `data.unity3d` の中を3か所だけ変えます。

- `resources.assets`：日本語の訳を TextAsset `lang-15` として3つ追加（UI・トレーニング・レビュー）
- `globalgamemanagers`：その3つを `Languages/lang-15` などの名前で読み込めるように登録
- `level1`：設定の言語一覧に「日本語」（値 15）を追加

圧縮ブロックは変えた部分だけを作り直し、それ以外はそのままコピーします。\
書き込んだファイルは読み直して確認してから、元のファイルと入れ替えます。

## ファイル

| ファイル | 内容 |
|---|---|
| `JA_install.bat` / `JA_uninstall.bat` | 入れる / 戻す（JDK を探して `PcJa.java` を実行） |
| `PcJa.java` | インストーラー本体 |
| `ja_ui.json` / `ja_training.json` / `ja_reviews.json` | 日本語の訳 |
| `README.txt` | 同梱の説明 |

## 注意

- 非公式のファンメイド MOD です。PC Tycoon 2 の開発元とは関係ありません。
- このリポジトリにゲームのファイルは含まれていません。
- 使用は自己責任でお願いします。

## English

An unofficial, free fan translation that **adds Japanese** to PC Tycoon 2 (Steam) as a 16th language. All original languages stay as they are.

- **Requirements:** Windows, the Steam version of the game, JDK 11 or newer.
- **Install:** download `PCTycoon2_JA.zip` from [Releases](../../releases/latest), close the game, run `JA_install.bat`, then choose 「日本語」 (the last entry) in the game's language setting.
- **Uninstall:** switch the game language away from Japanese first, then run `JA_uninstall.bat`. It restores `data.unity3d` from `data.unity3d.bak`.
- **What it changes:** only `data.unity3d` — three new TextAssets (`lang-15`), their Resources paths, and one entry in the language list. The patched file is checked before it replaces the original.

This is a fan project. It is not affiliated with or endorsed by the developers of PC Tycoon 2, and no game files are included in this repository.
