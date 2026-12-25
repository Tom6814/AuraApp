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

function onEvent(action) {
    if (action === 'remind') {
        aura.notify('阅读统计', '别忘了继续看你的漫画！');
    }
}
