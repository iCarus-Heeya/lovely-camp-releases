# 启动图的云端构建

## 需求与范围

后续正式 APK 必须包含已验收的启动图片。启动图由用户提供，保留现有目录的忽略规则。

## 架构与决策

已发布版本中的 10 张图片与本机图片逐张比对后整理为加密素材包。加密包和逐图 SHA-256 清单随源码版本管理，原始图片目录继续忽略。素材包使用 AES-256-CBC 和 PBKDF2-HMAC-SHA256；恢复前验证密文摘要和解密后的归档摘要。独立随机密钥分别存于本机 Git Credential Manager 和 GitHub Actions Secret，密钥不进入仓库、工作流日志或发布说明。

发布工作流先执行素材处理测试，再恢复图片。签名 APK 生成后逐项对照清单中的大小和摘要，缺失或替换会使发布失败。允许在保留既有图片的同时增加图片。人工触发工作流只运行构建和验证，不创建或修改 Release。

## 详细设计

- 素材包位于 `app/splash-assets/images.enc`，清单位于同目录的 `manifest.json`。归档内使用通用文件名，校验依据是图片内容，因而本机原文件名无需更改。
- `python scripts/splash_assets.py restore` 恢复已登记的图片，已有同内容图片不重复写入，目标存在不同内容时停止且不覆盖。云端通过 `CAMP_SPLASH_BUNDLE_KEY_V1` 注入密钥；本机可从专用凭据读取。
- 本机凭据目标为 `splash-assets.lovely-camp.invalid`，用户名为 `bundle-v1`。这是凭据管理器中的本地标识，不是网络服务；不需要将密钥值写入命令或文档。
- `python scripts/splash_assets.py verify-apk --apk <安装包路径>` 校验最终 APK 中的图片。工作流保存不含图片内容的校验报告。
- 用户有意更新本机图片后，使用 `python scripts/splash_assets.py pack` 重建加密包和清单，并提交二者。密钥沿用原值，本机原始图片不会随源码提交。
- 密钥一旦丢失，已有 GitHub Secret 仍可用于云端构建，但不能从 GitHub 读回。需要为新素材包重新生成密钥，并同步更新本机凭据和 GitHub Secret。

## 测试与缺陷经验

空目录恢复应与现有 10 张图片逐字节一致。测试覆盖重复恢复、错误密钥、损坏素材包、目标冲突、非法路径以及 APK 缺失或替换图片。云端使用手动验证运行测试、构建签名 APK 并检查最终 APK，不触发公开发布。

0.10.1 的云端 APK 曾因原图片目录被忽略而缺少启动图片。先前已发布的正式包包含 10 张原图，本次修复发布流程，已发布版本无需更换。

## 验证与发布记录

源码提交为 `7f1741ecb0a0d8a494c00af8c23226d8a1f9cb98`。[云端手动验证 50328904597](https://github.com/iCarus-Heeya/lovely-camp-releases/actions/runs/50328904597)成功完成 6 项素材异常测试、图片恢复、Android 单元测试、签名构建和 APK 图片校验。报告确认 10 张图片全部匹配，发布步骤均已跳过。

[本地测试](../../artifacts/candidates/20261218-splash-ci/unit-tests.log) · [本地恢复核对](../../artifacts/candidates/20261218-splash-ci/local-restore.json) · [云端工作流与报告](../../artifacts/candidates/20261218-splash-ci/cloud-workflow.json) · [线上版本未变化](../../artifacts/candidates/20261218-splash-ci/latest-unchanged.json)。现有 0.10.1 Release 保持不变。
