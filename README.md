# Audi TT RS 8S ★ → CarPlay

Press the steering-wheel ★ once to return to full-screen CarPlay from the Audi menu. The Audi map keeps its current colours. Disconnect the iPhone and ★ switches the map between day and night again.

**Version 0.4.0 was tested in a North American 2020 Audi TT RS** running `MHI2_US_AU43x_P5180 / MU1462`, with the star button assigned to **Day/night map**. The shortcut runs on TT AltScreen and installs through MIB2 Toolbox. You can install it over the original TT AltScreen or upgrade from shortcut version 0.3.0 r3.

[Download the 0.4.0 build kit](https://github.com/WifiDragon/tt-rs-star-carplay/releases/download/v0.4.0/TT-RS-Star-CarPlay-0.4.0-build-kit.zip) · [中文说明](#中文说明)

## Build the SD package

Extract the build kit. In that folder, run the command below with Python 3. Use `mod/tt/build/tt-zoom.jar` from your original TT AltScreen build or pass a backup ZIP containing that file.

```sh
python3 build_sd.py /path/to/tt-zoom.jar
```

This creates `TT-RS-P5180-StarOnly-0.4.0-SD.zip`.

## Install on the car

1. Park in P, keep the MMI powered and disconnect the iPhone. In **Vehicle settings → Steering wheel button assignment**, select **Day/night map**.
2. Extract the generated SD package to the card root. Merge the `Custom` and `mod` folders, keep any existing `mod/tt-star/tt-zoom.before` backup and insert the card in **SD1**.
3. Open **MQBCoding → Customization → TTStarCarPlay** in the Green Menu. To add that entry for the first time, go to **Customization → GreenMenu**, select **Install GreenMenu screens and scripts from Custom/GreenMenu** and reopen the menu.
4. Select **1. Check installed version**. When it shows `READY`, choose **2. Install star shortcut**. Once it shows `INSTALLED`, restart the MMI and reconnect the iPhone.

To restore the original TT AltScreen, park in P, disconnect the phone and use **3. Restore original TT AltScreen** in the same menu with the card in SD1. Restart the MMI after `RESTORED`.

## 中文说明

在奥迪菜单里短按方向盘上的 **★**，就能回到全屏 CarPlay，原厂地图保持当前配色。断开 iPhone 后，★ 恢复原来的功能，按一下就能切换地图昼夜。

**0.4.0 已在北美版 2020 款 Audi TT RS 上实车验证。** 车机固件为 `MHI2_US_AU43x_P5180 / MU1462`，原厂星键设为 **Day/night map（地图昼夜切换）**。安装需要车上已有可用的 CarPlay、MIB2 Toolbox 和 TT AltScreen。原版 AltScreen 和星键版 0.3.0 r3 都可以直接升级。

1. 下载并解压上方的构建包。在解压目录运行上面的 Python 命令，传入原版 AltScreen 构建目录里的 `mod/tt/build/tt-zoom.jar`，也可以传入包含该文件的备份 ZIP。
2. 将生成的 `TT-RS-P5180-StarOnly-0.4.0-SD.zip` 解压到 SD 卡根目录，合并同名文件夹，保留已有的 `tt-zoom.before` 备份。
3. 停车挂 P 挡，保持 MMI 供电，断开 iPhone，将星键设为 **Day/night map**。把卡插入 **SD1**，打开绿色菜单 **MQBCoding → Customization → TTStarCarPlay**。
4. 先选 **1. Check installed version**。看到 `READY` 后选 **2. Install star shortcut**。看到 `INSTALLED` 后重启 MMI，再接回 iPhone。

要恢复原版 AltScreen，停车挂 P 挡、断开手机，在同一菜单选 **3. Restore original TT AltScreen**。看到 `RESTORED` 后重启 MMI。[首次导入菜单与恢复步骤](sd/使用说明.txt)

## License and credits

This shortcut builds on Tristar10’s TT AltScreen port and the CarPlay work by harman-f. It is distributed under GPL version 3. [TT AltScreen source](https://github.com/Tristar10/audi-tt-8s-altscreen/tree/b11ce186dcab6fce7bb47d4c8ed1e0e7debc9d6d) · [MIB2 High Toolbox](https://github.com/jilleb/mib2-toolbox) · [License](LICENSE) · [Upstream notices](sd/mod/tt-star/source/NOTICE)
