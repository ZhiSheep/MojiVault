# 安卓模拟器开发记录

本记录针对云端无 `/dev/kvm` 的环境：Android 17（API 37）只能通过软件模拟运行，首次启动可能需要数分钟。构建通过不能代替模拟器或真机验证。

## 问题与隔离排查

- 宿主内存和磁盘均有余量，未观察到宿主 OOM。旧 AVD 的启动日志中，SystemUI 在 CPU 压力下启动超时，随后 system_server 的 watchdog 终止并重启了系统进程。
- 在独立的 `moji_clean` AVD 中重新测试，不删除、不覆盖旧 AVD 的数据。新 AVD 使用已安装的 `system-images/android-37.0/default/x86_64/` 镜像及独立、可写的 userdata。
- 该镜像为 `userdebug`。仅在此隔离测试设备的 `/data/local.prop` 中写入 `ro.hw_timeout_multiplier=10`，重启后 `getprop ro.hw_timeout_multiplier` 返回 `10`；系统已报告启动完成。此参数会延长应用启动和其他受其控制的超时，可能掩盖真机上的卡顿，不应用到真实设备或发行版。
- `-prop ro.hw_timeout_multiplier=10` 被该版本模拟器拒绝；不要把启动参数出现等同于属性生效。system_server watchdog 是独立机制，其日志中的设置变化不能证明此前已排队的检查会改变。

## 本次测试环境

模拟器和镜像位于 `/tmp/moji-avd`，隔离 AVD 位于 `/tmp/moji-clean/avds`；这些路径是本次云环境的临时路径，不应假定在其他机器或未来环境中存在。本次隔离 AVD 的关键启动参数为：

```sh
ANDROID_I_WANT_MY_TCG=yes \
ANDROID_EMULATOR_USE_SYSTEM_LIBS=1 \
ANDROID_AVD_HOME=/tmp/moji-clean/avds \
ANDROID_SDK_ROOT=/tmp/moji-avd \
  /tmp/moji-avd/emulator/emulator -avd moji_clean \
    -no-window -no-audio -no-boot-anim -no-snapshot -writable-system \
    -accel off -gpu lavapipe -cores 4 -memory 4096 -no-metrics
```

`-writable-system` 是本次启动时使用的参数；写入 userdata 并不依赖它。省略该参数后的完整启动尚未验证。

开始操作前应通过 `adb devices -l` 和 `adb -s <序列号> emu avd name` 核实目标确实为隔离 AVD；所有 ADB 指令显式指定该序列号。仅针对确认的 `userdebug` 测试设备，可用 `adb root` 写入独立 userdata 的 `/data/local.prop`，将 `ro.hw_timeout_multiplier=10` 加入文件并设置权限为 `0644`，然后重启并回读属性。不要对现有 AVD、实体设备或不明确身份的设备执行此操作。

可用 `adb -s <序列号> shell getprop sys.boot_completed` 检查系统启动，结合 `adb logcat` 检查 `ActivityManager`、`Watchdog`、`SurfaceFlinger`。本次 `adb install --no-streaming` 返回成功，应用进入主界面，完成主题切换并获取了明暗模式的真实截图。测试过程中仍出现过一次 SystemUI 无响应，因此不能认为问题已完全解决。软件截图和浏览器行为也不能替代真机验证。

快照恢复、重启后稳定性及无需额外启动参数的复用方式尚未验证。除非完成实际验证，不应依赖它们或将此环境描述为已完全修复。
