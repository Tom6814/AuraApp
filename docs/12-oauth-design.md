# OAuth2 授权登录与凭据下发方案

> 2027-01-02 与 Silver 确认方向后整理。目标：App 不再经手密码；授权后自动拉取服务器上已绑定的 JM/哔咔/拷贝凭据，实现自动重登。

## 现状（已确认的服务端能力）

JM-Aura server-rs 已有：

- 完整 OAuth2 authorization code + PKCE 实现（`server-rs/src/api/oauth.rs`），目前 scope 只服务 MCP 客户端；
- `/api/client/auth/login` 密码登录，签发 `accessToken`（会话）+ `refreshToken`（30 天，可刷新）；
- 服务端本来就保存上游凭据：`cred_set`（JM 用户名+密码）、`bika_cred_set`、`copy_cred_set`；
- redirect 白名单机制（目前只允许 https 和 loopback，且是 AI 客户端域名）。

## 方案

### 服务端新增（JM-Aura 仓库）

1. **官方 App 作为一等 OAuth client**
   - 固定 client_id `auraapp-official`（或动态注册亦可，但固定更简单）；
   - `redirect_allowed` 放行自定义 scheme `auraapp://oauth/callback`——当前实现强制 https，需要为 App 开一个明确例外（只允许这一个精确 URI 前缀，不放开任意自定义 scheme）；
   - App 的授权**不受 MCP 爱发电赞助门槛限制**（`mcp_sponsor_only` 只针对 MCP scope）。

2. **token 签发区分 scope**
   - 授权请求带 `scope=app`（新 scope）；code 里记录 scope；
   - `/api/mcp/oauth/token`（或新 `/api/client/auth/oauth/token`）用 code 换 token 时，scope=app 的签发与 `client_login` 相同的 `accessToken + refreshToken + user` 结构，而不是 MCP token；
   - PKCE 强制 S256。

3. **凭据下发端点** `GET /api/client/auth/credentials`
   - Bearer 鉴权；
   - 返回该用户已绑定的上游凭据：JM 用户名/密码、哔咔、拷贝（有什么返回什么）；
   - 明文密码本来就存在服务器（自动重登所需），传输依赖 HTTPS；响应 `Cache-Control: no-store`；
   - 可考虑只允许 scope=app 签发的 token 调用。

### App 侧（AuraApp）

1. 登录页改为主按钮「**用浏览器授权登录**」：
   - 打开 Custom Tab/系统浏览器到 `https://web2.jmco.cc/api/mcp/oauth/authorize?response_type=code&client_id=auraapp-official&redirect_uri=auraapp://oauth/callback&scope=app&code_challenge=…&code_challenge_method=S256`；
   - 用户在网页登录（或已登录）→ 确认授权 → 浏览器跳 `auraapp://oauth/callback?code=…`，Android intent-filter 把链接带回 App；
   - App 用 code + verifier 换 token，存入现有加密存储。
2. 拉 `/api/client/auth/credentials`，写入本地各源账号存储 → 之后 JM/哔咔掉登录态可以静默重登。
3. 保留密码登录作为降级路径（小字「其他登录方式」），因为网页授权依赖浏览器可用。
4. `AndroidManifest` 注册 `auraapp` scheme 的 intent-filter（`android:launchMode` 需为 singleTask/singleInstance 避免开第二个实例）。

### 安全要点

- code 一次性、10 分钟过期（服务端已有）；
- PKCE S256 强制，code 即使被截获也无法换 token；
- App 不持有 client_secret（公开客户端，符合 RFC 8252 移动应用 OAuth 最佳实践）；
- 凭据下发仅 HTTPS + no-store；本地落库走现有加密存储。

### 上线顺序

服务端先部署（token/credentials 端点上线无破坏性）→ App 发版。旧版 App 不受影响（密码登录仍在）。
