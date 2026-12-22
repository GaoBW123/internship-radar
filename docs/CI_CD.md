# GitHub Actions CI/CD

工作流文件：[ci-cd.yml](../.github/workflows/ci-cd.yml)

## 流程

```text
本地 git push origin main
        │
        ▼
backend tests ─┐
                ├─► build & push GHCR images ─► SSH deploy
frontend build ┘
```

- 推送到 `main`：运行后端单测、前端构建，构建并推送 `backend` / `frontend` 镜像，然后 SSH 到服务器执行 `docker compose pull` 和 `docker compose up -d`。
- Pull Request：只跑后端单测和前端构建，不推送镜像、不部署。
- 手动触发：Actions 页面执行 `workflow_dispatch`；只有 `main` 分支会推送镜像并部署。
- 镜像标签同时包含 `latest` 和 `sha-<完整 commit SHA>`。服务器部署使用 SHA 标签，便于回滚。
- 部署前会把仓库里的 `docker-compose.yml` 同步到服务器并覆盖服务器上的同名文件；不会覆盖 `.env`。
- 同一分支的流水线串行执行，避免两个部署同时运行。

## 一次性配置

### 1. 服务器准备

服务器上需要：

- Docker Engine + Docker Compose v2，且部署用户 `ubuntu` 已加入 `docker` 组，执行 `docker ps` 不需要 sudo；
- 项目目录 `~/internship-radar`（如果路径不同，修改工作流顶部的 `SERVER_APP_DIR` 和 [docker-compose.yml](../docker-compose.yml) 的镜像地址）；
- 该目录下已有 `.env`、`sql/`、`deploy/` 等文件；
- 安全组/防火墙允许从 GitHub Actions 访问 SSH（默认 TCP 22）。GitHub-hosted runner 的出口 IP 是动态的，演示项目通常直接放行 TCP 22；更严格的环境建议使用自托管 runner 或只放行 GitHub Actions IP 段。至少使用 key-only 登录，不要开启密码登录。

服务器上验证：

```bash
docker compose version
docker ps
cd ~/internship-radar
test -f .env && echo ".env ok"
```

### 2. 生成部署 SSH key

在服务器上生成专用 key，只把公钥加入 `authorized_keys`：

```bash
mkdir -p ~/.ssh
chmod 700 ~/.ssh
ssh-keygen -t ed25519 -C "github-actions@internship-radar" -f ~/.ssh/github_actions -N ""
cat ~/.ssh/github_actions.pub >> ~/.ssh/authorized_keys
chmod 600 ~/.ssh/authorized_keys
cat ~/.ssh/github_actions
```

最后一条命令输出的是私钥，需要完整复制到 GitHub 仓库的 `SERVER_SSH_KEY` secret；不要发到聊天或截图。

### 3. GitHub 仓库 secrets

仓库 → Settings → Secrets and variables → Actions → New repository secret：

| Secret | 示例 | 必填 |
|---|---|---|
| `SERVER_HOST` | 服务器公网 IP 或域名 | 是 |
| `SERVER_USER` | `ubuntu` | 是 |
| `SERVER_SSH_KEY` | 上一步生成的私钥全文（含 BEGIN/END 行） | 是 |
| `SERVER_PORT` | `22` | 否，默认 22 |

部署用户需要能在 `~/internship-radar` 内读取 `.env`，并能直接运行 `docker` 和 `docker compose`。

### 4. GHCR 镜像可见性

流水线使用 `GITHUB_TOKEN` 推送镜像到：

- `ghcr.io/gaobw123/internship-radar-backend`
- `ghcr.io/gaobw123/internship-radar-frontend`

这两个地址同时出现在 [ci-cd.yml](../.github/workflows/ci-cd.yml) 和 [docker-compose.yml](../docker-compose.yml)，如果 GitHub 用户名或仓库归属变化，需要两处一起修改。

服务器部署命令没有配置 `docker login`，所以这两个 GHCR package 需要是 **Public**：

1. 先推送一次代码，让 Actions 的 `Build and push images` job 成功；
2. 打开 GitHub → 头像 → Packages，进入两个 package；
3. Package settings → Danger Zone → Change visibility → Public。

如果首次部署因为 package 仍为 private 而失败，把两个 package 改为 Public 后，在 Actions 里重新运行失败的 `Deploy to server` job 即可。

如果希望镜像保持 private，需要在服务器上提前用有 `read:packages` 权限的 PAT 登录：

```bash
docker login ghcr.io
# username: GitHub 用户名
# password: PAT
```

登录状态会保存在部署用户的 Docker 配置中，后续流水线的 `docker compose pull` 可以使用它。当前工作流不负责在服务器上创建这个登录。

## 自动更新

首次配置完成后：

```bash
git add .
git commit -m "feat: ..."
git push origin main
```

推送后就会自动执行测试、镜像构建与服务器更新。GitHub Actions 页面能看到每个 job 的状态；服务器端部署命令最后会执行 `docker compose ps`，并等待 backend/frontend 健康检查通过。

注意：当前流水线**不会自动执行数据库迁移**。如果新提交包含 `sql/` 下的新迁移，需要先按 [DEPLOYMENT_4C4G.md](DEPLOYMENT_4C4G.md) 在服务器上执行对应 SQL，再重新运行部署。已有数据卷不会重新执行 MySQL init 脚本。

## 回滚

每次部署的镜像都会保留 `sha-<commit>` 标签。回滚时在服务器执行：

```bash
cd ~/internship-radar
export IMAGE_TAG=sha-<目标提交完整SHA>
docker compose pull backend frontend
docker compose up -d --no-build --wait backend frontend
```

同时需要把代码 `git revert` 或切回对应提交，避免下次推送再次覆盖回滚结果。

## 后端测试

`@SpringBootTest` 的上下文测试需要 MySQL、Redis 和 RabbitMQ。默认 CI 只运行纯单测；如需在本地执行完整上下文测试：

```bash
RUN_SPRING_CONTEXT_TESTS=true ./mvnw test
```

运行前需要保证本地开发环境变量和依赖服务可用。
