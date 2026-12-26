function onAction(action) {
    aura.log('收到动作：' + action);
    if (action === '发送通知') {
        aura.notify('AuraApp 脚本插件', '这是一条来自沙箱脚本的通知');
    } else if (action === '计数测试') {
        var count = parseInt(aura.getPref('count') || '0', 10) + 1;
        aura.setPref('count', String(count));
        aura.log('计数器当前值：' + count);
    } else {
        aura.log('未知动作');
    }
}
