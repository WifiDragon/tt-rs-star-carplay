# Audi TT RS 8S ★ → CarPlay

With an iPhone connected, a short press of the steering-wheel ★ recalls the full CarPlay interface from the Audi menu. Version **0.4.0** targets the factory **Day/night map** button assignment. After the phone disconnects, the button switches the factory map colours again.

**Supported setup.** North American TT RS 8S with `MHI2_US_AU43x_P5180 / MU1462`, working CarPlay, MIB2 Toolbox and the matching TT AltScreen application already installed. The installer accepts the verified original AltScreen or shortcut version **0.3.0 r3**.

**Test status.** On a 2020 TT RS, **0.3.0 r3** recalled full CarPlay but also switched the factory map colours on the same press. **0.4.0** passed 13 desktop integration scenarios with the P5180 event queue and navigation handler, including disconnection and reconnection. In-car verification of 0.4.0 is pending.

## Build the SD package

Download or clone this repository. From its root, run the following command with Python 3 and the original `mod/tt/build/tt-zoom.jar` from your completed TT AltScreen build or SD backup. You may also pass a backup ZIP containing that JAR. The upstream release ZIP alone does not contain this built file. See the [upstream TT AltScreen release](https://github.com/Tristar10/audi-tt-8s-altscreen/releases/tag/v1.0.0).

```sh
python3 build_sd.py /path/to/tt-zoom.jar
```

The builder checks the original JAR, both generated variants and the final archive. It creates a new file named `TT-RS-P5180-StarOnly-0.4.0-SD.zip` in the current directory. Its SHA-256 is `14407fc6807e84daa6fc2307931febe10b8b24fafeb91907f9101b6f1df0602c`.

## Install and restore

1. Park in P, keep the MMI powered and disconnect the iPhone. In **Vehicle settings → Steering wheel button assignment**, select **Day/night map**.
2. Extract the generated ZIP to the root of the SD card. Merge the `Custom` and `mod` folders and keep any existing `mod/tt-star/tt-zoom.before` backup. Insert the card in **SD1**.
3. Open **MQBCoding → Customization → TTStarCarPlay** in the Green Menu. If the entry is missing, open **Customization → GreenMenu**, choose **Install GreenMenu screens and scripts from Custom/GreenMenu**, then reopen the Green Menu.
4. Select **1. Check installed version**. The heading should name **0.4.0 Day/night map**. When the final line starts with `READY`, select **2. Install star shortcut**. After `INSTALLED`, restart the MMI and reconnect the phone. If Check reports `ALREADY INSTALLED`, 0.4.0 is already present. If it reports `STOP`, use the message to identify which prerequisite failed.
5. To remove the shortcut and keep TT AltScreen, park in P, disconnect the phone and choose **3. Restore original TT AltScreen** with the card in SD1. Restart the MMI after `RESTORED`.

## 中文说明

连接 iPhone 后，从奥迪主菜单短按方向盘 **★** 可调出完整 CarPlay。0.4.0 针对原厂星键设为 **Day/night map（地图昼夜切换）** 的情况。预期连接时只打开 CarPlay，断开后恢复切换地图配色。

适用车型为北美 TT RS 8S，主机固件为 `MHI2_US_AU43x_P5180 / MU1462`。车上需要已有可用的 CarPlay、MIB2 Toolbox，以及对应的原版 TT AltScreen 或星键版 0.3.0 r3。**r3 已在一辆 2020 TT RS 上验证**，但同一次短按也会切换原厂地图昼夜。**0.4.0 已通过 13 组桌面联合测试，仍待实车验证。**

在本仓库根目录运行上面的 Python 命令，传入自己完成 AltScreen 构建后得到的 `mod/tt/build/tt-zoom.jar`，或包含这个文件的备份 ZIP。仅下载上游的发行 ZIP 还需要先完成 AltScreen 构建。生成的安装包解压到 SD 卡根目录，合并文件夹并保留已有的 `tt-zoom.before` 备份。

停车挂 P 挡，保持 MMI 供电、断开手机，将星键设为 **Day/night map**，插卡到 **SD1**。在绿色菜单 **MQBCoding → Customization → TTStarCarPlay** 选择 **1. Check installed version**，显示 `READY` 后再选 **2. Install star shortcut**。显示 `INSTALLED` 后重启 MMI、接回手机。要撤销星键改动，在同一菜单选 **3. Restore original TT AltScreen**，显示 `RESTORED` 后重启，即可恢复原版 AltScreen。首次导入菜单及停车验证步骤见[中文安装与恢复说明](sd/使用说明.txt)。

## License and credits

This add-on builds on Tristar10’s TT AltScreen port, commit `b11ce186dcab6fce7bb47d4c8ed1e0e7debc9d6d`. The upstream notices credit the CarPlay core to harman-f. The add-on code is distributed under GPL version 3. [TT AltScreen source](https://github.com/Tristar10/audi-tt-8s-altscreen/tree/b11ce186dcab6fce7bb47d4c8ed1e0e7debc9d6d) · [MIB2 High Toolbox](https://github.com/jilleb/mib2-toolbox) · [License](LICENSE) · [Upstream notices](sd/mod/tt-star/source/NOTICE)
