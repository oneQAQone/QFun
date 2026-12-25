// 在菜单回调里调用 requestStatus(url)，服务应返回形如 {"status":"ok"} 的 JSON。
void requestStatus(String url) {
    qfun.http.get("status", url, "statusResult");
}

void statusResult(Object response) {
    if (!response.ok()) {
        toast(response.code == 0 ? "请求失败 " + response.error : "HTTP " + response.code);
        return;
    }
    Map data = response.json();
    toast("服务状态 " + data.get("status"));
}
