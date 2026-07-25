# Cushion Cinema / 垫影院

> 一个把 MP4 视频播放在 Minecraft 原版坐垫像素屏上的实验性 Fabric 服务端 Mod。

**垫影院**会把视频缩小为像素画面：每一个像素是一个彩色坐垫，坐垫与其下方完整方块微微重合。坐垫提供 16 种颜色，支撑方块提供 8 个亮度档，因此一共有 **128 种可显示颜色**。

它不使用会向周围扩散的 Light 方块。每个像素的明暗只由自己下方的方块决定，所以明亮像素不会把相邻的暗像素照亮。

> [!WARNING]
> 这是为 Minecraft **26.3 Snapshot 3** 编写的实验项目，不保证能用于其他 Minecraft 版本，也不保证 Mojang 之后的快照继续保留相同的坐垫渲染行为。

## 给普通玩家：三步播放视频

### 第一步：把 MP4 放进服务器文件夹

把视频文件，例如 `badapple.mp4`，放到：

```text
服务器根目录\config\caidianqwq\videos\
```

第一次启动 Mod 后，这个文件夹会自动创建。开发环境则是：

```text
run-snapshot3\config\caidianqwq\videos\
```

### 第二步：在游戏中输入命令

管理员在游戏聊天栏输入：

```mcfunction
/caidianpalette playmp4 badapple.mp4
```

服务器会在后台转码。转码成功后，屏幕会生成在管理员前方并开始循环播放。

### 第三步：需要暂停、继续或清理时

```mcfunction
/caidianpalette stopall
/caidianpalette resume
/caidianpalette clearall
```

- `stopall`：暂停在当前画面，不丢失视频进度。
- `resume`：从暂停的位置继续。
- `clearall`：删除 Mod 生成的坐垫和支撑方块，并恢复它生成屏幕前替换的方块。

**不用重启服务器。** 放入新 MP4，或替换同名 MP4 后，再执行一次 `playmp4` 就会重新读取并转码。

## 安装服务器

需要使用下列版本组合：

| 软件 | 必须版本 |
| --- | --- |
| Minecraft Java | `26.3-snapshot-3` |
| Fabric Loader | `0.19.3` 或更新版本 |
| Fabric API | `0.155.0+26.3` 或更新版本 |
| Java | 25 |

将下面两个 JAR 放到服务器的 `mods` 文件夹：

1. 本项目构建的 `caidianqwq-0.1.0.jar`
2. 对应版本的 Fabric API JAR

然后正常启动 Fabric 服务器即可。控制命令需要 OP 权限。

### 联机玩家需要安装 Mod 吗？

正常情况下不需要。屏幕由原版方块和原版坐垫实体组成，服务器负责转码、生成和更新。玩家只需使用对应的 Minecraft snapshot 3 客户端进入服务器。

## 还必须安装：ffmpeg

Mod 不需要 Python，但需要 **ffmpeg** 来读取 MP4。

最简单的方法是安装 ffmpeg 并将 `ffmpeg.exe` 所在目录加入服务器系统的 `PATH`。测试方法是在服务器命令行运行：

```text
ffmpeg -version
```

如果不想修改 PATH，可以设置环境变量 `CAIDIANQWQ_FFMPEG` 为 `ffmpeg.exe` 的完整路径。Windows PowerShell 示例：

```powershell
setx CAIDIANQWQ_FFMPEG "D:\tools\ffmpeg\bin\ffmpeg.exe"
```

设置环境变量后需要重启服务器。它只影响 ffmpeg 的查找路径；日常换视频不需要重启。

## 选择分辨率

不填分辨率时默认是 `64x36`。想指定分辨率，在命令最后加上预设名称：

```mcfunction
/caidianpalette playmp4 badapple.mp4 80x45
```

在游戏中输入到分辨率位置时，按 **Tab** 就能看到所有可选项。

| 分辨率 | 坐垫/像素数 | 适合情况 |
| --- | ---: | --- |
| `32x18` | 576 | 最省性能，适合先测试。 |
| `48x27` | 1,296 | 轻量使用。 |
| `64x36` | 2,304 | 默认推荐。 |
| `80x45` | 3,600 | 服务器性能足够时的清晰档。 |
| `96x54` | 5,184 | 危险档，需要确认。 |
| `128x72` | 9,216 | 危险档，需要确认。 |
| `160x90` | 14,400 | 很危险，需要确认。 |
| `192x108` | 20,736 | 极危险，可能卡死服务器。 |

危险档不会因误输入立即执行。第一次会显示警告；确认风险后，在最后加 `confirm`：

```mcfunction
/caidianpalette playmp4 badapple.mp4 128x72 confirm
```

一块屏幕有大量实体和频繁方块更新。请先从 `64x36` 或 `80x45` 测试，观察 TPS 后再提升。

## 全部命令

| 命令 | 用途 |
| --- | --- |
| `/caidianpalette` | 生成默认 `64x36` 的颜色校准板。 |
| `/caidianpalette create 80x45` | 生成指定大小的颜色校准板。 |
| `/caidianpalette checkerboard 64x36` | 生成亮/暗交错测试板，用来观察相邻像素会不会串光。 |
| `/caidianpalette playmp4 文件.mp4 [分辨率]` | 后台转码 MP4，然后播放。 |
| `/caidianpalette stop` / `stopall` | 暂停当前画面。 |
| `/caidianpalette resume` | 继续当前视频。 |
| `/caidianpalette clear` / `clearall` | 清除当前屏幕并恢复原方块。 |
| `/caidianpalette play 文件.cqv` | 播放预先转好的旧 CQV 文件；普通玩家通常不需要它。 |

屏幕是**水平铺在地面上**的，不是竖直电视墙。它会占用与分辨率相同大小的地面区域，请在空旷地方使用。生成后不要手动破坏或放置屏幕范围内的支撑方块；结束时使用 `clearall`。

## 视频会怎样被处理？

每次使用 `playmp4`，服务器都会：

1. 使用 ffmpeg 以 20 FPS 读取 MP4。
2. 等比缩小到你选的分辨率，空白部分用黑边补齐，不会拉伸变形。
3. 将每个像素映射到根据游戏内校准截图测量的 128 色坐垫调色板。
4. 直接在内存中播放，不创建 CQV 文件。

因此原始 MP4 会保留在视频目录中；下次播放同一个文件时会再次转码。高分辨率和长视频需要更多内存、CPU 和等待时间。

## 为什么画面和原视频不完全一样？

这是 128 色像素屏，不是完整 RGB 显示器。高对比、主体清晰、颜色变化较慢的视频效果最好。`badapple` 这类黑白或高对比视频通常非常适合。

画面颜色已经根据当前 snapshot、坐垫重合高度和实际截图校准。若更改资源包、着色器、亮度设置、Minecraft 版本或坐垫高度，颜色表现可能会变化。

## 给开发者：构建项目

在工程根目录执行：

```powershell
.\gradlew.bat build
```

成品 JAR 位于：

```text
build\libs\caidianqwq-0.1.0.jar
```

`start-minecraft.bat` 会启动带开发环境的 snapshot 3 客户端。项目中的可选 `tools\video_to_palette.py` 是预转 CQV 的工具，不是 MP4 自动播放功能的前置条件。

## 许可

本项目使用 [MIT License](LICENSE)。
