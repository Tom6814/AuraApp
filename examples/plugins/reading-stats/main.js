function page_stats() {
    var history = aura.history();
    var totalPages = 0;
    var comics = {};
    for (var i = 0; i < history.length; i++) {
        var entry = history[i];
        totalPages += (entry.pageIndex || 0) + 1;
        comics[entry.comicId] = true;
    }
    var comicCount = 0;
    for (var key in comics) { comicCount++; }

    var children = [
        { type: 'text', text: '你的阅读数据', style: 'titleLarge' },
        { type: 'spacer', height: 8 },
        { type: 'card', children: [
            { type: 'text', text: '最近 50 条历史记录', style: 'titleMedium' },
            { type: 'spacer', height: 6 },
            { type: 'text', text: '漫画：' + comicCount + ' 部', style: 'bodyLarge' },
            { type: 'text', text: '累计页数：' + totalPages + ' 页', style: 'bodyLarge' },
            { type: 'text', text: '记录数：' + history.length + ' 条', style: 'bodyLarge' }
        ]},
        { type: 'spacer', height: 12 },
        { type: 'button', title: '提醒我继续阅读', action: 'remind', fill: true },
        { type: 'textButton', title: '刷新数据', action: 'refresh' }
    ];

    for (var j = 0; j < Math.min(history.length, 5); j++) {
        var item = history[j];
        children.push({ type: 'divider' });
        children.push({
            type: 'text',
            text: (item.title || item.comicId) + ' · 第 ' + ((item.pageIndex || 0) + 1) + ' 页',
            style: 'bodyMedium'
        });
    }

    return { type: 'column', spacing: 4, children: children };
}

function onEvent(action, payload) {
    if (action === 'open-stats') {
        aura.openPage('stats');
    }
    if (action === 'remind') {
        aura.notify('阅读统计', '别忘了继续看你的漫画！');
    }
    if (action === 'save-note') {
        aura.notify('阅读统计', '笔记已保存');
    }
    if (action === 'input:note' && payload) {
        aura.setPref('detail-note', payload);
    }
    if (action === 'switch:collect') {
        aura.setPref('collect-stats', payload === 'true' ? 'on' : 'off');
    }
}

function block_stats_banner() {
    var history = aura.history();
    return { type: 'row', spacing: 8, children: [
        { type: 'text', text: '已记录 ' + history.length + ' 条阅读历史', style: 'bodyMedium' },
        { type: 'textButton', title: '详情', action: 'open-stats' }
    ]};
}

function block_detail_note() {
    var note = aura.getPref('detail-note') || '';
    return { type: 'column', spacing: 6, children: [
        { type: 'input', key: 'note', hint: '给这部作品写点笔记…', value: note },
        { type: 'button', title: '保存笔记', action: 'save-note', fill: false }
    ]};
}

function block_stats_settings() {
    var enabled = aura.getPref('collect-stats') !== 'off';
    return { type: 'column', spacing: 4, children: [
        { type: 'switch', key: 'collect', title: '记录阅读统计', value: enabled },
        { type: 'text', text: '关闭后插件不再读取历史数据。', style: 'bodySmall' }
    ]};
}

function mark_reading(payload) {
    var info = payload ? JSON.parse(payload) : {};
    aura.notify('阅读统计', '已标记：' + (info.comicTitle || '当前漫画'));
}

function onAction(action, payload) {
    if (action === 'mark_reading') { mark_reading(payload); }
}
// 页面整页替换演示：顶替内建漫画详情页（卸载插件即恢复原版）
function override_detail(contextJson) {
    var comic = {};
    try { comic = JSON.parse(contextJson || '{}'); } catch (e) {}
    var note = aura.getPref('detail-note') || '';
    return { type: 'column', spacing: 8, children: [
        { type: 'text', text: '插件替换的详情页', style: 'labelSmall' },
        { type: 'image', url: comic.coverUrl || '', height: 220 },
        { type: 'text', text: comic.title || '未知作品', style: 'titleLarge' },
        { type: 'text', text: comic.author || '', style: 'bodyMedium' },
        { type: 'text', text: '来源：' + (comic.source || ''), style: 'labelSmall' },
        { type: 'divider' },
        { type: 'input', key: 'note', hint: '给这部作品写点笔记…', value: note },
        { type: 'button', title: '保存笔记', action: 'save-note', fill: true },
        { type: 'text', text: '这是演示插件替换的极简详情页。禁用或卸载「阅读统计」插件即可恢复内建详情页。', style: 'bodySmall' }
    ]};
}

