# LDHud · Forge 1.20.1 / KubeJS 6

仅在 `client_scripts` 中提供。把 [类型声明](ldhud.d.ts) 放入客户端脚本目录供编辑器使用；已生成同名全局声明时只保留一份。无需 MAA。示例监听服务端自定义 `meter` 频道，收到 `{value: 42}` 后显示数值：

```js
function InitMeter() {
    const hud = LDHud.create('demo_meter')
    hud.build(root => {
        root.text('amount').size(72, 12).anchor('bottom_right').pos(6, 42)
            .align('right').color('#FFFFFF').shadow(true)
    })
    hud.onUpdate((view, model, restored) => {
        view.node('amount').showText(String(model.value))
        view.visible(model.value > 0)
    })
    NetworkEvents.dataReceived('meter', event => {
        hud.update({ value: event.data.getInt('value') })
    })
}
InitMeter()
```

- 每个 HUD 有独立 ID，内部节点 ID 不重复。先注册回调，再提交数据。首次 `update` 或恢复时依次执行 `build`、`onResize`、`onUpdate`；后续更新不重建。初始隐藏，调用 `visible(true)` 开启。`onTick(view)` 在玩家在场且已构建时执行，隐藏时也可用来恢复显示；不要每帧提交数据。打开菜单或 F1 暂停绘制，不丢数据。
- `update` 只接受 JSON 可表示的普通数据，先从网络标签提取数字、字符串、布尔和数组。客户端脚本重载后按 ID 在新作用域恢复最后一份快照，`restored` 为真时不重放动画。登出清空所有快照和节点；重新进入等新包。`remove()` 注销并清除快照。同名替换会释放旧界面，数据结构不兼容时换 ID。
- `panel/image/progress` 用 `texture` 指定资源路径；先 `anchor` 再 `pos`，相对父节点指定角定位。`progress` 先设置满格尺寸，用 `fill(0.5, true)` 纵向填充，锚定底边向上增长，传 false 横向。`item` 用 `showItem`，空或无效 ID 隐藏并返回 false；`text` 用 `showText`，空串隐藏。`raw()` 返回原生 UIElement。节点只展示，不接收鼠标。
- 存在 Gnetum 缓存造成恢复延迟时只关闭 `ldlib2:script_hud` 的缓存。独立页面和机器容器继续使用原有接口。
