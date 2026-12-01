# fish for Android 🐟

全屏网页容器 App——把任意网站变成没有浏览器 UI 的原生 App，专为手机上看短剧、读小说设计。

## 为什么用它

把网页添加到桌面时，三星/Chrome 会套一层浏览器外壳：底部有前进/后退/主页/书签/标签页/菜单一整排按钮，还有地址栏，非常碍眼。fish 用原生 WebView 直接全屏加载网页，**没有这些浏览器 UI**，只保留你要看的网页本身。

## 功能

- **真全屏**：状态栏/导航栏隐藏，内容延伸到刘海区域；无地址栏、无浏览器底栏
- **视频全屏**：网页点全屏时用原生全屏接管，横屏铺满；返回键还原
- **呼出设置**：从屏幕**右边缘向左滑动**，弹出毛玻璃设置面板（点遮罩关闭）
  - 改网址 / 立即打开
  - 常用站点一键切换、添加、删除
  - 页面缩放 ±（30%–250%）
  - 桌面 / 手机 UA 切换
  - 清除缓存并刷新
- **无登录密码**：打开即用
- **局域网可用**：允许 HTTP 明文，`usesCleartextTraffic=true`

## 默认首页

`https://www.baidu.com`。网址和常用站点由你自己添加，仓库内不含任何私人站点地址。

## 安装

下载 Releases 里的 `fish.apk`，在手机上允许"安装未知来源应用"后打开。

## 源码结构

```
app/src/main/java/com/fish/android/MainActivity.java   # 核心：全屏 WebView、视频全屏、边缘滑动设置
app/src/main/AndroidManifest.xml                        # 权限、全屏主题
app/src/main/res/                                       # 图标、字符串、样式
```

## 构建

需要 JDK 17 + Android SDK（platform 34 + build-tools）+ Gradle 8.7：

```bash
./gradlew assembleRelease
# 产物：app/build/outputs/apk/release/app-release-unsigned.apk
```

>_buildtools/ 目录是本机构建工具（JDK/SDK/Gradle），很大，已加入 .gitignore，不入库。
