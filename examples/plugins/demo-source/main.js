// 数据源插件契约演示：四个 source_* 函数即构成完整数据源。
// 真实插件会用 aura.httpGet 抓自己的上游站；这里演示解析与返回格式。
var BASE = 'http://10.0.2.2:8472';

function fetchJson(path) {
    var body = aura.httpGet(BASE + path);
    if (!body) { return null; }
    try { return JSON.parse(body); } catch (e) { return null; }
}

function source_home(sourceKey) {
    var data = fetchJson('/home');
    if (!data) { return []; }
    return data;
}

function source_search(sourceKey, query, page) {
    var data = fetchJson('/search?q=' + encodeURIComponent(query) + '&page=' + page);
    if (!data) { return []; }
    return data;
}

function source_detail(sourceKey, id) {
    var data = fetchJson('/comic/' + id);
    if (!data) { return {}; }
    return data;
}

function source_chapter(sourceKey, chapterId) {
    var data = fetchJson('/chapter/' + chapterId);
    if (!data) { return { pages: [] }; }
    return data;
}
