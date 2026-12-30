# 译聊 + 游戏 App：译聊、单词勇者、二人麻将、五子棋、象棋、三国身份局

这个仓库里有五个原生安卓 App，都是用一个全屏 WebView 加载游戏页面，不需要联网也能玩。

| App | 模块目录 | 下载 |
| --- | --- | --- |
| 五子棋 | `app/` | [gomoku.apk](https://github.com/mronexie-cloud/GitHub/releases/latest/download/gomoku.apk) |
| 象棋 | `xiangqi/` | [xiangqi.apk](https://github.com/mronexie-cloud/GitHub/releases/latest/download/xiangqi.apk) |
| 三国身份局 | `sanguo/` | [sanguo.apk](https://github.com/mronexie-cloud/GitHub/releases/latest/download/sanguo.apk) |
| 译聊（多人聊天 + 翻译） | `chat/` | [chat.apk](https://github.com/mronexie-cloud/GitHub/releases/latest/download/chat.apk) |
| 订阅卡包（自动续费管理、续费提醒、月度账单） | `subs/` | [subs.apk](https://github.com/mronexie-cloud/GitHub/releases/download/subs/subs.apk) |
| PDF编辑器（改原文、批注、签名、合并页面） | `pdfeditor/` | [pdfeditor.apk](https://github.com/mronexie-cloud/GitHub/releases/download/pdfeditor/pdfeditor.apk) |
| 账号卡包（邮箱/手机号绑定了哪些 App） | `wallet/` | [wallet.apk](https://github.com/mronexie-cloud/GitHub/releases/download/wallet/wallet.apk) |
| 卡包記賬（銀行卡卡包 + 記賬） | `kabaon/`（舊網頁版 `kabao/`） | [kabao.apk](https://github.com/mronexie-cloud/GitHub/releases/download/kabao/kabao.apk) |
| 神行定位（虚拟定位：地图选点、摇杆、路线行走） | `shenxing/` | [shenxing.apk](https://github.com/mronexie-cloud/GitHub/releases/download/shenxing/shenxing.apk) |
| 二人麻将（联网） | `mahjong/` | [mahjong.apk](https://github.com/mronexie-cloud/GitHub/releases/latest/download/mahjong.apk) |
| 死亡倒计时（每年发 Gmail 提醒） | `deathclock/` | [deathclock.apk](https://github.com/mronexie-cloud/GitHub/releases/download/deathclock/deathclock.apk) |
| 环球收款（跨境收款演示版） | `crosspay/` | [crosspay.apk](https://github.com/mronexie-cloud/GitHub/releases/download/crosspay/crosspay.apk) |
| AI成片（免费生成知识短视频） | `video/` | [video.apk](https://github.com/mronexie-cloud/GitHub/releases/download/video/video.apk) |
| 0基础英语发音（零基础英语语法闯关，带发音） | `grammar/` | [grammar.apk](https://github.com/mronexie-cloud/GitHub/releases/download/grammar/grammar.apk) |
| 单词勇者（打怪背英语单词） | `english/` | [english.apk](https://github.com/mronexie-cloud/GitHub/releases/latest/download/english.apk) |
| 全屏翻译（屏幕实时翻译） | `translator/` | [translator.apk](https://github.com/mronexie-cloud/GitHub/releases/download/translator/translator.apk) |
| 关系透视眼（五环节框架学思维：拆句、潜台词、逻辑漏洞、关系网） | `thinking/` | [thinking.apk](https://github.com/mronexie-cloud/GitHub/releases/download/thinking/thinking.apk) |

**苹果手机版：** 用 Safari 打开 https://mronexie-cloud.github.io/GitHub/ ，选游戏后通过"分享 → 添加到主屏幕"安装。苹果版文件在 `ios/` 目录，和安卓版互不影响。

每次推送到 main 分支，GitHub Actions 都会自动检查能不能编译。`releases/latest` 的下载链接要在 Actions → Build APK → Run workflow 手动更新；有自己下载标签的 App，改到它的目录时会更新它自己的链接。

象棋 App 支持完整走法规则、人机对战（电脑会往后计算 4 步）和双人对战，被将军时手机会震动，同样会自动保存棋局。

三国身份局是单机五人局（你 + 4 名电脑），开局可以挑选身份和武将，出牌时有特效和牌名语音。牌名语音由 `tts/` 目录里的工作流用中文神经网络语音合成，已经嵌在游戏页面里。

五子棋 App 相比网页版多了几项功能：

- 桌面图标，竖屏全屏运行
- 落子时轻微震动，分出胜负时长震一下
- 自动保存棋局，退出后再打开会接着上次的局面
- 支持人机和双人两种模式，可以悔棋

## 打包成 APK

有两种方法，任选一种。

### 方法一：用 GitHub 自动打包（不用装任何软件）

1. 注册或登录 GitHub，新建一个仓库（Public 或 Private 都可以）。
2. 解压本压缩包，把里面的**全部文件**上传到仓库。
   - 一定要包含 `.github` 文件夹。它是隐藏文件夹，电脑上可能看不到，需要先打开"显示隐藏文件"。
3. 上传完成后，进入仓库的 **Actions** 页面，会看到 "Build APK" 自动开始运行，大约需要 3～5 分钟。
4. 运行完成后点进去，在页面底部的 **Artifacts** 区域下载 `gomoku-apk`。
5. 解压得到 `app-debug.apk`，发到手机上安装。
   - 安装时如果提示"未知来源"，在设置里允许安装即可。

### 方法二：用 Android Studio

1. 安装 [Android Studio](https://developer.android.com/studio)。
2. 选择 **Open**，打开这个文件夹，等待 Gradle 同步完成（第一次会下载依赖）。
3. 在菜单中选择 **Build → Build App Bundle(s) / APK(s) → Build APK(s)**。
4. 生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

## 修改游戏

五子棋本体是 `app/src/main/assets/index.html`，象棋是 `xiangqi/src/main/assets/index.html`。改完重新打包就能生效。

- 应用名称：`app/src/main/res/values/strings.xml`
- 应用图标：`app/src/main/res/mipmap-*/ic_launcher.png`
- 包名：`app/build.gradle.kts` 里的 `applicationId`，当前是 `com.zlc.gomoku`

## 说明

- 生成的是 debug 版 APK，自己安装、分享给朋友都没问题。
- 如果要上架应用商店，需要另外生成签名的 release 版本。

## 二人麻将联网说明

房主点"创建房间"得到 6 位房间号，好友输入房间号加入。消息通过公共 MQTT 服务器中转（房间号第一位表示线路：1 = broker.emqx.io，2 = broker.hivemq.com，3 = test.mosquitto.org），不需要自己搭服务器。房主的手机负责发牌和判定规则，所以房主离开房间后本局结束。`tests/mj-e2e.js` 会在 GitHub Actions 里用两个浏览器自动测试联机。

## 译聊说明

输入同一个房间名的人进入同一个聊天室，人数不限。每个人选择自己的语言，别人发来的消息会自动翻译成这种语言（Google 翻译，备用 MyMemory），原文同时显示。消息用房间名做 AES-GCM 加密后，同时经过 broker.emqx.io 和 broker.hivemq.com 两台公共服务器中转，任一台故障时仍可聊天。新加入的人能看到最近 50 条消息。按住麦克风说话发语音消息（像微信一样先把录音发出去），随后自动转成文字，每个人看到翻译成自己语言的文字，也可以听原声或让手机用自己的语言朗读。语音通话里可以打开「翻译字幕」，每个人说的话实时变成字幕并翻译给其他人，可选自动朗读。`tests/chat-e2e.js` 在 GitHub Actions 里用 4 个不同语言的浏览器做联机测试。

## 环球收款说明（演示版）

跨境收款 App 的第 1 期：完整界面 + 模拟数据，不涉及真实资金。

- 收款：多币种收款账户（USD/EUR/GBP/CNY/MYR/SGD/THB）、收款链接和二维码（含客户付款页模拟）、电商店铺回款（Shopify、Amazon、Shopee、Lazada、TikTok Shop）、USDT 收款（TRC20/ERC20/Polygon，可自动换成法币）
- 换汇：实时跳动的演示汇率，锁定 30 秒
- 汇款 / 提现：中国银行卡、支付宝、DuitNow、PayNow、PromptPay，需要先走一遍实名认证，进度一步步更新
- 流水：每笔交易都能看到复式记账分录（`crosspay/src/main/assets/core.js`，第 2 期换成 Blnk 账本）

所有演示账户号、链接和链上地址都故意做成无效格式，不能真的收付款。`tests/crosspay-core.test.js` 检查账本平衡、手续费、余额不足和二维码。

**第 2 期（沙盒）**：`crosspay-server/` 是后端服务，接 Airwallex 沙盒（全球账户、存款模拟、换汇、汇款、对账）、Stripe 测试环境（收款链接）和 BTCPay Server 测试网（加密收款），三家的 Webhook 都校验签名，同一笔钱只入账一次。App 在「我的 → 连接服务器」里填地址和令牌即可切换到沙盒模式。部署和申请密钥的步骤见 [crosspay-server/README.md](crosspay-server/README.md)。

## 神行定位说明

原生安卓 App（Kotlin + Compose，地图用 MapLibre），用系统自带的「模拟位置应用」功能，不需要 Root。

- 首次使用按 App 里的开启向导做：打开开发者模式，把「神行定位」设为模拟位置应用，允许悬浮窗。
- 定点、悬浮摇杆、沿道路自动行走（单次 / 往返 / 绕圈）、收藏分组、GPX / KML 导入导出、高德 / GPS / 百度坐标换算。
- 用真实位置的应用（1.1）：在设置里勾选，打开它们时自动暂停模拟，离开约 8 秒后继续。需要「使用情况访问」权限。
- 系统会给模拟位置打上标记，其他 App 能识别出来。请用于开发测试和保护隐私，不要用来打卡作弊。
- 国内地图是高德，海外地图和搜索是 OpenStreetMap（OpenFreeMap、Nominatim、OSRM），都不需要 Key。

坐标换算、行走、链接识别等逻辑的测试在 `shenxing/src/test/`，每次打包前自动运行。
