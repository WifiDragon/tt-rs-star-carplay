# Audi TT RS 8S ★ → CarPlay

Short-press the steering-wheel ★ in the Audi menu to open full-screen CarPlay. The Audi map keeps its current colours. Disconnect the iPhone and ★ switches the map between day and night again. **Shortcut 0.4.0 was tested in a North American 2020 Audi TT RS** on `MHI2_US_AU43x_P5180 / MU1462`.

**[Download the ready-to-use SD installer](https://github.com/WifiDragon/tt-rs-star-carplay/releases/download/v0.4.0-sd2/TT-RS-P5180-StarOnly-0.4.0-SD2.zip)** · [中文说明](#中文说明)

This shortcut extends **Tristar10’s TT AltScreen**. Its cockpit display comes from the TT port of **aberbic’s Audi Virtual Cockpit AltScreen**, built on **harman-f’s CarPlay secondary-screen work**. **tfourj’s Audi A6** project showed how a steering-wheel button could call up CarPlay. On the TT RS we adapted the star button to P5180, kept the map colours steady while CarPlay is connected, and added SD installation and restore. [Tristar10’s GitHub](https://github.com/Tristar10) · [TT AltScreen](https://github.com/Tristar10/audi-tt-8s-altscreen) · [aberbic’s Audi project](https://github.com/aberbic/Audi-MHI2-Virtual-Cockpit-Altscreen-CarPlay-AndroidAuto) · [harman-f’s research](https://github.com/harman-f/mhi2_altscreen_carplay) · [tfourj’s A6 project](https://github.com/tfourj/MIB2-Patcher/tree/v1.4.0) · [Credits and project history](CREDITS.md)

## Build the same installer from an empty folder

You need Python 3.8 or newer. With Git, run the three commands below. Without Git, download and extract the source ZIP, open a terminal in the extracted folder and run the last command. Both downloads include the build files and credits. [Download the source ZIP](https://github.com/WifiDragon/tt-rs-star-carplay/archive/refs/heads/main.zip)

```sh
git clone --depth 1 https://github.com/WifiDragon/tt-rs-star-carplay.git
cd tt-rs-star-carplay
python3 build_sd.py
```

On Windows use `py -3 build_sd.py`. The builder uses the Python standard library and creates **`TT-RS-P5180-StarOnly-0.4.0-SD2.zip`** in the current directory. It prints the ZIP’s SHA-256 and checks it against the release. You can build it before going to the car.

## Set up TT AltScreen on the car

If your car already has the matching TT AltScreen or the 0.3.0 r3 star shortcut, skip to **Install the star shortcut**. For a first installation, the car needs working CarPlay and MIB2 High Toolbox on the supported P5180 / MU1462 head unit. Park in P and keep the MMI powered throughout. [MIB2 High Toolbox](https://github.com/jilleb/mib2-toolbox)

1. Download the upstream **tt-cockpit-carplay-v1.0.0.zip**. Copy the `Custom` and `mod` folders inside it to the SD card root, then insert the card in **SD1**. [TT AltScreen release](https://github.com/Tristar10/audi-tt-8s-altscreen/releases/tag/v1.0.0)
2. In the Green Menu, go to **MQBCoding → Customization → GreenMenu**, import the screens and scripts from `Custom/GreenMenu`, then reopen the menu. In **Customization → TTCarPlay**, run **check** and then **export**. This saves `lsd.jxe` and `dio_manager` under `mod/tt/export/` on the card.
3. On the computer, copy the card’s project folders to disk. From the folder containing `mod`, run `python3 mod/tt/pc/build.py` (Windows: `py -3 mod/tt/pc/build.py`). For this upstream build use Python 3.10+ and Java 11+ with internet access. Copy the generated `mod/tt/build/` and `mod/tt/user/` contents back to the same paths on the card.
4. Unplug the iPhone, return the card to SD1 and select **TTCarPlay → install**. After installation, restart the MMI, reconnect the iPhone and check that CarPlay opens. [Upstream installation guide](https://github.com/Tristar10/audi-tt-8s-altscreen#installing)

## Install the star shortcut

1. Park in P, keep the MMI powered and unplug the iPhone. Select **Day/night map** under **Vehicle settings → Steering wheel button assignment**.
2. Extract **the SD2 installer ZIP** to the card root. Merge `Custom` and `mod`, keeping your existing `mod/tt-star/tt-zoom.before` backup. Insert the card in **SD1**.
3. Open **MQBCoding → Customization → TTStarCarPlay** in the Green Menu. To add that entry for the first time, import the screens and scripts from `Custom/GreenMenu` as above. Select **1. Check installed version**. After `READY`, select **2. Install star shortcut**. After `INSTALLED`, restart the MMI and reconnect the phone. `ALREADY INSTALLED` means you already have shortcut 0.4.0.
4. Press MENU to return to Audi, then short-press ★ to open CarPlay. To remove the shortcut later, park, disconnect the phone and select **3. Restore original TT AltScreen** with the card in SD1. Restart after `RESTORED`.

## 中文说明

在奥迪菜单里短按方向盘上的 **★**，就能回到全屏 CarPlay，原厂地图保持当前配色。断开 iPhone 后，★ 恢复切换地图昼夜。**0.4.0 已在北美版 2020 款 Audi TT RS 上实车验证**，车机固件为 `MHI2_US_AU43x_P5180 / MU1462`。

这套插件接在 **Tristar10 的 TT AltScreen** 上。仪表地图沿用了 **aberbic** 在 Audi Virtual Cockpit 上的工作，更早的 CarPlay 副屏实现来自 **harman-f**。星键的灵感来自 **tfourj** 在奥迪 A6 上做的按键映射。我们针对 TT RS 改写了短按和界面切换逻辑，解决了打开 CarPlay 时原厂地图也跟着切换昼夜的问题，并做了可独立构建、安装和恢复的 SD 包。[Tristar10 的 GitHub](https://github.com/Tristar10) · [TT 项目](https://github.com/Tristar10/audi-tt-8s-altscreen) · [原 Audi 仪表项目](https://github.com/aberbic/Audi-MHI2-Virtual-Cockpit-Altscreen-CarPlay-AndroidAuto) · [CarPlay 副屏研究](https://github.com/harman-f/mhi2_altscreen_carplay) · [A6 按键项目](https://github.com/tfourj/MIB2-Patcher/tree/v1.4.0) · [完整致谢与改动说明](CREDITS.md)

**先在电脑上做安装包。** 在空文件夹中运行页面上方的三行命令，最后一行 `python3 build_sd.py` 会生成 `TT-RS-P5180-StarOnly-0.4.0-SD2.zip`。整个过程只用公开文件，不需要接车或提供 JAR。也可以直接下载同一份成品。[下载 SD 安装包](https://github.com/WifiDragon/tt-rs-star-carplay/releases/download/v0.4.0-sd2/TT-RS-P5180-StarOnly-0.4.0-SD2.zip)

**原厂车机先装 TT AltScreen。** 如果车上已有对应的 AltScreen 或星键版 r3，直接跳到下一段。第一次安装须有可用的原厂 CarPlay 和 MIB2 High Toolbox，停车挂 P 挡并保持供电。

1. 下载上游 `tt-cockpit-carplay-v1.0.0.zip`，把里面的 `Custom`、`mod` 合并到卡根目录，插入 **SD1**。在绿色菜单 **MQBCoding → Customization → GreenMenu** 导入 `Custom/GreenMenu`，退出再打开绿色菜单。[TT AltScreen 下载](https://github.com/Tristar10/audi-tt-8s-altscreen/releases/tag/v1.0.0)
2. 进入 **Customization → TTCarPlay**，先选 **check**，再选 **export**。卡上的 `mod/tt/export/` 会出现本车的 `lsd.jxe` 和 `dio_manager`。
3. 将卡内项目复制到电脑。在含有 `mod` 文件夹的目录运行 `python3 mod/tt/pc/build.py`。这一步用 Python 3.10+、Java 11+ 和联网；Windows 命令见上方。完成后把 `mod/tt/build/` 和 `mod/tt/user/` 里的产物复制回卡上相同位置。
4. 断开 iPhone，把卡插回 SD1，在 **TTCarPlay → install** 安装。完成后重启 MMI，接回手机确认 CarPlay 能打开。[上游安装说明](https://github.com/Tristar10/audi-tt-8s-altscreen#installing)

**再装星键插件。** 断开手机，在车辆设置里把方向盘星键设为 **Day/night map（地图昼夜切换）**。把星键 SD2 安装包解压到卡根目录，合并同名文件夹并保留已有的 `tt-zoom.before` 备份。插入 SD1，按上一步的方法导入新增菜单，打开 **MQBCoding → Customization → TTStarCarPlay**。先选 **1. Check installed version**，看到 `READY` 后选 **2. Install star shortcut**。显示 `INSTALLED` 后重启 MMI，再接回 iPhone。若要恢复原版 AltScreen，在同一菜单选 **3. Restore original TT AltScreen**，看到 `RESTORED` 后重启。

## What changed in SD2

SD2 delivers the same 0.4.0 application in a self-contained SD package. At install time it reads the shared part of the **installed, hash-verified** AltScreen application and combines it with the files on the card. It checks the entire JAR before replacing the installed copy. The target 0.4.0 application SHA-256 is `04adb6ad029ece9d77fc1fd90c7939e967e131f891d5fe5713f901a9beaf2558`. The original release is still available. To reproduce its older ZIP with your own original AltScreen JAR, run `python3 build_sd.py /path/to/tt-zoom.jar`. [Original 0.4.0 release](https://github.com/WifiDragon/tt-rs-star-carplay/releases/tag/v0.4.0)

## License and credits

The project code is distributed under GPL version 3. The credits cover the original authors, the Audi A6 button research, upstream navigation work and development tools. [Credits and project history / 完整致谢](CREDITS.md) · [License](LICENSE) · [Original upstream notice](sd/mod/tt-star/source/NOTICE)
