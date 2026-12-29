# NiceVPN 2.0

NiceVPN 2.0 是一款基于 **Clash（mihomo）** 内核的 Android 代理客户端。应用可从公开订阅源自动抓取免费节点、测速筛选，并在首页完成全局 / 规则 / 直连三模式切换，同时实时展示真实 IP 与落地 IP、网速以及网络环境波动。

- 应用名称：`NiceVPN 2.0`
- 包名：`com.nicevpn.v2`
- 版本：`versionName = 2.0.0`，`versionCode = 2`
- 最低系统：Android 8.0（API 26）
- 目标系统：Android 15（API 35）
- 界面：Kotlin + Jetpack Compose + Material 3，黑曜石底色搭配翡翠绿 / 青色高光

## 功能说明

### 1. 免费在线节点抓取

首页提供 **免费抓取节点** 按钮。`FreeNodeScraper` 会并发访问多条已在构建环境实测可用的公开 Clash YAML 与 Base64 / 明文 URI 订阅，解析：

- Clash YAML 中的 `proxies:` 列表
- `ss://`、`vmess://`、`vless://`、`trojan://`、`hysteria2://` / `hy2://`

随后去重、并发 TCP 延迟探测，自动挑选 20–30 个最快可达节点，生成干净的 Clash YAML。也支持自定义订阅导入；请求会按以下 User-Agent 依次回退：

1. `ClashMetaForAndroid/2.11.2.Meta`
2. `clash.meta`
3. `mihomo/1.18.0`

若响应头包含 `profile-title`，会自动做 Base64 解码。

内置订阅源（2026-12-29 构建机实测可返回有效节点）：

- `https://raw.githubusercontent.com/PuddinCat/BestClash/refs/heads/main/proxies.yaml`
- `https://raw.githubusercontent.com/peasoft/NoMoreWalls/master/list.meta.yml`
- `https://raw.githubusercontent.com/ermaozi/get_subscribe/main/subscribe/clash.yml`
- `https://raw.githubusercontent.com/ermaozi01/free_clash_vpn/main/subscribe/clash.yml`
- `https://raw.githubusercontent.com/kooker/FreeSubsCheck/main/mihomo.yaml`
- `https://raw.githubusercontent.com/mahdibland/ShadowsocksAggregator/master/Eternity.yml`
- `https://raw.githubusercontent.com/zhangkaiitugithub/passcro/main/speednodes.yaml`
- `https://tt.vg/freeclash`
- `https://cdn.jsdelivr.net/gh/vxiaov/free_proxies@main/clash/clash.provider.yaml`
- `https://raw.githubusercontent.com/peasoft/NoMoreWalls/master/list.txt`
- `https://raw.githubusercontent.com/ermaozi/get_subscribe/main/subscribe/v2ray.txt`
- `https://raw.githubusercontent.com/freefq/free/master/v2`
- `https://raw.githubusercontent.com/mahdibland/V2RayAggregator/master/sub/sub_merge_base64.txt`

免费节点由第三方公开分享，可用性和安全性无法保证，请自行判断使用风险。

### 2. 全局 / 规则 / 直连三模式快切

首页提供醒目的三段切换器：`全局` / `规则` / `直连`。连接后通过 Clash External Controller 调用 `PATCH /configs`，实时写入 `global` / `rule` / `direct`。

### 3. 真实 IP 与落地 IP

首页并排展示：

- **真实 IP**：绕过本地代理直连查询，依次回退 `https://myip.ipip.net/json`、`https://ipwho.is/?lang=zh-CN`、`http://ip-api.com/json/?lang=zh-CN`，显示 IP、国家、城市、ISP。
- **落地 IP**：连接后通过本地 Clash 代理 `127.0.0.1:7890` 查询出口 IP，并显示国家旗帜与中文地理信息；未连接时会明确标注。

连接、切换模式、切换节点后会自动刷新，也可手动刷新。

### 4. 实时网速

每秒更新下载 `↓` 与上传 `↑` 速度。连接后优先读取 Clash `/traffic`；若内核尚未给出流量，则回退到 Android `TrafficStats` 差值。同时显示本次会话累计接收 / 发送字节。

### 5. 网络环境波动

每 2 秒探测一次，滚动记录最近 30 个样本，计算：

- RTT 延迟（ms）
- 抖动（ms，相邻样本绝对差的平均值）
- 丢包率（%）
- 稳定度：`极佳` / `稳定` / `轻微波动` / `波动较大`

首页使用 Compose Canvas 绘制带辉光的实时波形图。

## 架构

```
Compose UI  ->  HomeViewModel
                 |-- FreeNodeScraper（订阅下载 / YAML+URI 解析 / 去重 / 测速）
                 |-- ClashConfigFactory（生成 mixed-port 7890 + External Controller 9090）
                 |-- IpLookup / SpeedMonitor / FluctuationMonitor
                 `-- NiceVpnService（前台 VpnService）
                        |-- libclash.so（官方 mihomo Android ARM64）
                        `-- hev-socks5-tunnel（TUN -> SOCKS5 127.0.0.1:7890）
```

YAML 解析使用 Android 兼容的 `org.snakeyaml:snakeyaml-engine:2.8`，并设置：

- `setCodePointLimit(20 * 1024 * 1024)`
- `setAllowDuplicateKeys(true)`

工程不引入 JVM 版 `org.yaml:snakeyaml`，也不依赖 `java.beans.*`。

原生库打包方式：

- `android:extractNativeLibs="true"`
- `useLegacyPackaging = true`
- 仅打包 `arm64-v8a`

为满足最终 APK 小于 25 MiB 的限制，内置官方 mihomo **v1.19.20** Android ARM64 可执行文件，并命名为 `app/src/main/jniLibs/arm64-v8a/libclash.so`。更新的官方 Android 内核压缩后已接近或超过该体积上限。

## 构建说明

环境要求：

- JDK 17 或更高
- Android SDK 35
- 可访问 Google Maven / Maven Central

```bash
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew testDebugUnitTest
./gradlew assembleRelease
cp app/build/outputs/apk/release/app-release.apk release/NiceVPN-2.0.apk
```

Release 签名使用仓库内 `app/nicevpn-release.jks`（仅用于本项目安装包签名）。

## 安装包下载

- 仓库内 APK：[`release/NiceVPN-2.0.apk`](release/NiceVPN-2.0.apk)
- 直链：https://raw.githubusercontent.com/hajimiha177-boop/NiceVPN-2.0/refs/heads/main/release/NiceVPN-2.0.apk

当前安装包仅包含 `arm64-v8a` 原生库，适用于 64 位 ARM Android 设备。首次连接时系统会请求 VPN 授权。

## 使用提示

1. 安装并打开 NiceVPN 2.0。
2. 点击 **免费抓取节点**，等待测速完成。
3. 选择节点，按需切换 `全局` / `规则` / `直连`。
4. 点击 **连接**，授予 VPN 权限。
5. 在首页查看真实 IP、落地 IP、网速和网络波动波形。

## 许可与声明

本项目用于学习与研究网络代理客户端实现。请遵守所在地法律法规，不要将免费公共节点用于违法用途。mihomo 与 hev-socks5-tunnel 分别遵循其上游开源许可证。
