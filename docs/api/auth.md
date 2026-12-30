# 认证与当前用户

[通用约定](README.md)

| 请求 | 输入 | 成功时的 data |
| --- | --- | --- |
| `POST /api/auth/register` | 用户名、密码、确认密码，可选昵称和手机号 | 新用户 ID |
| `POST /api/auth/login` | `username`、`password` | `userId、username、nickname、role、token` |
| `GET /api/auth/me` | 登录请求头 | `userId、username、nickname、phone、role、status、createTime、updateTime` |
| `POST /api/auth/logout` | 登录请求头，无正文 | null |

## 注册与登录

注册的 `username` 长 3–20 位，允许英文字母、数字、下划线。`password` 和 `confirmPassword` 长 6–32 位且相同。可选 `nickname` 最长 50 位，`phone` 按手机号格式校验。用户名已存在返回 1004。

登录时用户名长 3–20 位，密码长 6–100 位。凭据不正确返回 1005。成功后用 `data.token` 请求当前用户信息。退出后清除客户端保存的登录状态，避免继续携带已失效的令牌。
