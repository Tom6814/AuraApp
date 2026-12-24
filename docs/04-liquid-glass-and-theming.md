# 04. 皮肤、主题与液态玻璃评估

## 1. 视觉目标

已确认方向：

- 以 Material Design 3 为主；
- 默认使用 AuraApp 品牌色，但用户可修改；
- 支持多套皮肤；
- 支持自定义背景、模糊、遮罩、透明度；
- 默认主题不使用液态玻璃；Devin-watch 的 Liquid Glass 只作为后续可选实验材质；
- 整体要“舒服”，但低端设备占用必须低。

## 2. Devin-watch Liquid Glass 现状

Devin-watch 中的实现位于 `app/src/main/java/com/example/ui/liquid/`，主要文件：

- `LiquidGlass.kt`：Compose 组件、背景捕获、交互缩放、材质变体；
- `LiquidGlassRenderer.kt`：CPU fallback 渲染器；
- `LiquidGlassRuntimeShader.kt`：Android 14+ AGSL/RuntimeShader GPU 路径；
- `LiquidGlassBars.kt` / `LiquidGlassButtons.kt`：底部栏和按钮封装；
- `licenses/GLISSE-MIT.txt`：Glisse MIT 许可。

该实现改编自 Glisse，许可允许复用、修改和再发布，但必须保留版权与许可文本。

## 3. 关键技术结论

### GPU 路径

- `RuntimeShader` 需要 Android 14（API 34）及以上。
- GPU 路径适合实时液态玻璃。
- 适合导航栏、底部操作条、浮动按钮、看板娘面板、弹层等小面积组件。

### CPU fallback

- Android 14 以下会走 CPU 渲染。
- 当前实现对每个玻璃表面按位图逐像素计算，成本不低。
- Android 7/低端机如果全局使用，容易造成卡顿、发热、内存上涨。

### Compose 背景捕获

液态玻璃不是普通半透明色，而是捕获背景像素后折射。它天然比普通 MD3 表面更贵，必须限制使用面积和刷新频率。

## 4. 推荐质量分级

| 档位 | 设备/系统 | 渲染策略 |
|---|---|---|
| High | Android 14+，内存和 GPU 较好 | 实时 RuntimeShader 液态玻璃 |
| Medium | Android 8–13 | 静态/低频液态玻璃，或普通模糊 + 半透明材质 |
| Low | Android 7、低内存设备、省电模式 | 默认关闭实时玻璃，仅半透明 MD3 表面 |
| Reader | 阅读器正文区域 | 默认不使用复杂玻璃，以保证滚动和图片解码 |

建议设置项：

```text
液态玻璃：始终关闭 / 自动 / 始终开启（默认：始终关闭）
视觉效果：高 / 均衡 / 省电（默认：均衡）
背景模糊：0–32dp
背景遮罩：0–80%
背景饱和度：50–160%
```

`自动` 逻辑只在未来用户主动选择后生效，建议：

- API 34+ 且设备内存足够：High；
- API 26–33：Medium；
- API 24–25 或低内存：Low；
- 省电模式：强制 Low 或 Medium-low。

## 5. 适用位置

### 推荐使用

- 底部导航/Navigation Suite 容器；
- 阅读器底部控制条（但不做实时高刷）；
- 看板娘浮动面板；
- 模式切换卡片；
- 对话框、底部抽屉；
- 小型浮动操作按钮。

### 不推荐使用

- 漫画封面网格的每一张卡片；
- 长列表中的大量 item；
- 阅读器正文图片区域；
- 全屏连续滚动背景；
- 下载进度列表的每一行。

## 6. 主题系统

不能只支持 `light/dark`，而应按 token 设计：

```kotlin
data class AuraThemeSpec(
    val id: String,
    val name: String,
    val colorScheme: AuraColorTokens,
    val typography: AuraTypographyTokens,
    val shape: AuraShapeTokens,
    val background: AuraBackgroundSpec,
    val glass: AuraGlassSpec,
    val reader: AuraReaderThemeSpec,
)
```

主题包应该能控制：

- primary/secondary/tertiary/surface/outline 等 Material 3 color roles；
- 深色、浅色、AMOLED；
- 字体和标题字族；
- 圆角、卡片高度、分隔线；
- 背景图片、模糊、遮罩、渐变；
- 液态玻璃强度；
- 阅读器宽度、行距、页边距、背景色。

## 7. 默认主题建议

第一版至少内置 4 套：

1. **Aura 默认**：延续 JM-Aura 的暖橙/纸质风；
2. **Material You**：Android 12+ 使用系统动态色，低版本回退静态色；
3. **午夜黑/AMOLED**：低亮度阅读和省电；
4. **清透玻璃（可选实验）**：液态玻璃展示主题；不作为默认主题，只在高性能档位提供完整效果。

## 8. 自定义背景建议

用户可选择：

- 纯色；
- 渐变；
- 本地图片；
- 模糊半径；
- 遮罩透明度；
- 饱和度；
- 是否跟随主题变暗；
- 是否在阅读器禁用背景。

自定义背景必须做性能和隐私处理：

- 图片导入后压缩/缩放；
- 不在列表滚动时重复解码；
- 大图缓存尺寸按屏幕上限；
- 阅读器可强制使用干净背景。

## 9. 实现注意

如果复用 Devin-watch 代码，需要：

1. 保留 Glisse MIT license；
2. 把包名从 `com.example.ui.liquid` 改成 AuraApp 正式包名；
3. 把质量档和降级策略做成公共配置；
4. 不要在低端机默认启用实时捕获；
5. 为 API 24–33 提供静态替代材质；
6. 在 Android 7 模拟器/真机上实测帧率和内存。
