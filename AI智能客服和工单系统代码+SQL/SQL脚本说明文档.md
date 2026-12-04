# AI 智能客服和工单系统 · 数据库脚本导入说明

本项目用到 **两个数据库**，导入数据时两个都要处理，项目才能正常运行：

| 数据库 | 存什么 | 对应脚本 |
| --- | --- | --- |
| **MySQL** | 业务数据（用户、知识库、文档、片段、模型配置、会话、工单等） | `ai_work_order.sql` |
| **PostgreSQL + PGVector** | 向量数据（知识片段的 Embedding 向量） | `ai_work_order_vector.sql` |

> 简单说：MySQL 存“文字和业务”，PostgreSQL 存“向量”。两个脚本分别导入到对应的数据库里。

---

## 一、准备工作（先装好这些软件）

1. **安装 MySQL**（建议 8.x），默认端口 `3306`。
2. **安装 PostgreSQL + pgvector 扩展**，默认端口 `5432`。
   - 详细安装步骤见喂饭教程文档 **《09-Windows本地安装PostgreSQL与PGVector》**，一步步跟着装即可。
   - ⚠️ 一定要装 **pgvector 扩展**，否则向量脚本会报 `type "vector" does not exist`。
3. **安装数据库管理工具**：
   - **Navicat for MySQL** —— 用来连 MySQL。
   - **Navicat for PostgreSQL** —— 用来连 PostgreSQL。
   - 如果你装的是 **Navicat Premium**，一个软件就够了（它同时支持 MySQL 和 PostgreSQL）。
   - ⚠️ **Navicat for MySQL 连不了 PostgreSQL**，反之亦然，别用错工具。

---

## 二、导入 MySQL 业务数据（`ai_work_order.sql`）

1. 打开 **Navicat for MySQL**，新建连接，连上本地 MySQL：
   - 主机 `localhost`、端口 `3306`、用户名 `root`、密码填你本地 MySQL 的密码（项目默认是 `123456`）。
2. 在连接上**新建数据库**：
   - 数据库名：`ai_work_order`
   - 字符集：`utf8mb4`
   - 排序规则：`utf8mb4_general_ci`
3. **双击进入 `ai_work_order` 数据库** → 右键 → **运行 SQL 文件…** → 选择 `ai_work_order.sql` → 开始。
4. 刷新左侧，能看到下面 11 张表，就说明导入成功：

```text
user                      用户
ai_model_config           AI 模型配置
prompt_template           Prompt 模板
knowledge_base            客服知识库
knowledge_document        知识文档
knowledge_segment         知识片段
customer_chat_session     客服会话
customer_chat_message     会话消息
customer_chat_source      回答引用来源
ticket_category           工单分类
service_ticket            工单
```

---

## 三、导入 PostgreSQL 向量数据（`ai_work_order_vector.sql`）

> 前提：第一步里的 **PostgreSQL 和 pgvector 扩展已经装好**（见 09 文档）。

1. 打开 **Navicat for PostgreSQL**，新建连接，连上本地 PostgreSQL：
   - 主机 `localhost`、端口 `5432`、用户名 `postgres`、密码 `123456`（或你安装 PostgreSQL 时设置的密码）。
2. 新建数据库：
   - 数据库名：`ai_work_order_vector`
3. **双击进入 `ai_work_order_vector` 数据库** → 右键 → **运行 SQL 文件…** → 选择 `ai_work_order_vector.sql` → 开始。

> 当前向量脚本使用标准 `INSERT`，兼容 Navicat 和 psql。旧版 `COPY ... FROM stdin` 脚本在 Navicat 中可能把数据行当成 SQL，导致语法错误，请使用当前版本重新导入。重复执行会删除并重建向量表，已有自定义向量数据请先备份。
   - 这个脚本已经包含了 `CREATE EXTENSION vector` + 建表 + 24 条向量数据 + ivfflat 索引，**可以直接执行、也可以重复执行**（重复执行会先清空旧表再重建，数据不会翻倍）。
4. 刷新左侧，能看到 `customer_service_segment_vector` 表、里面有 24 条向量数据，就说明导入成功。

---

## 四、核对项目配置（`application.yml`）

项目后端配置文件在：

```text
ai_work_order/springboot/src/main/resources/application.yml
```

默认配置如下，**如果你本地的端口 / 账号 / 密码和下面不一样，就改这里对应的值**：

```yaml
# MySQL 业务库
url: jdbc:mysql://localhost:3306/ai_work_order?...
username: root
password: 123456

# PostgreSQL 向量库
pgvector:
  url: jdbc:postgresql://localhost:5432/ai_work_order_vector
  username: postgres
  password: 123456
  tableName: customer_service_segment_vector
  dimension: 1024
```

⚠️ 这里的 `tableName` 和 `dimension` 必须和向量脚本对得上：脚本建的表就叫 `customer_service_segment_vector`，字段是 `vector(1024)`。改了其中一个，另一个也要跟着改，否则查询会报表不存在或维度不匹配。

---

## 五、导入完还要做一件事：填真实 API Key

脚本里已经预置了两条 AI 模型配置（DeepSeek 聊天模型、百炼向量模型），接口地址和模型名都填好了，但 **API Key 是空的**（数据库里是 `NULL`），不填上真实的 Key 没法调用模型。

登录管理端 → 左侧【AI模型配置】→ 编辑里面的聊天模型和向量模型：

- **API Key**：填你自己申请的真实 Key，这是唯一必须补的字段。
- **接口地址**：脚本里已填好（DeepSeek 是 `https://api.deepseek.com`，百炼是 `https://dashscope.aliyuncs.com/compatible-mode/v1`）。如果换服务商，注意填的是 OpenAI 兼容**基础地址**，不要填到 `/chat/completions` 或 `/embeddings` 这一层。
- **模型名称**：脚本里已填好，聊天模型 `deepseek-chat`、向量模型 `text-embedding-v4`。换服务商时改成对方公布的模型标识。

⚠️ **向量模型要特别注意**：脚本里的 24 条向量是用 **1024 维**的向量模型生成的。如果你换成输出维度不同的向量模型，旧向量和新问题的向量就不在同一个空间里，检索结果会不准。这时候要么换回 1024 维的模型，要么在【知识片段管理】页面点「全部向量化」，用你自己的模型把 24 条片段重新生成一遍。

---

## 六、常见问题

- **执行向量脚本报 `type "vector" does not exist`**
  → PostgreSQL 没装 pgvector 扩展，回看 09 文档把扩展装上。

- **Navicat for MySQL 打不开 PostgreSQL 的库**
  → 正常现象，它只支持 MySQL。PostgreSQL 要用 **Navicat for PostgreSQL** 或 **Navicat Premium**。

- **中文乱码**
  → MySQL 数据库字符集要用 `utf8mb4`；导入时确保脚本文件是 UTF-8 编码。

- **向量脚本执行时提示表已存在 / 冲突**
  → 本脚本已带 `DROP TABLE IF EXISTS ... CASCADE`，可以重复执行；如果仍报错，确认你连的是 `ai_work_order_vector` 这个库。

- **AI 客服回答「知识库中暂未找到足够相关的资料。」**
  → 说明这次检索一条片段都没命中。先确认向量脚本导入成功、`knowledge_segment` 里的片段是「已向量化」状态；再看接待台顶部的**相似度阈值**是不是调得太高，调低一点重试。

- **AI 功能报「模型配置不完整，请先补充接口地址、API Key 和模型名称」**
  → 就是第五节说的，脚本里的 API Key 是空的，去【AI模型配置】里把两条配置的 Key 都填上。

- **不想导入向量数据**
  → 也可以不导入 `ai_work_order_vector.sql`，自己在管理端【知识片段管理】页面对知识片段执行「全部向量化」重新生成向量（前提是在【AI模型配置】里配好了可用的向量模型和真实 API Key）。

---

## 七、整体启动顺序

```text
1. 装好 MySQL、PostgreSQL（含 pgvector 扩展）
2. 导入 ai_work_order.sql          → MySQL 的 ai_work_order 库
3. 导入 ai_work_order_vector.sql   → PostgreSQL 的 ai_work_order_vector 库
4. 按需修改 application.yml 的账号 / 密码 / 端口
5. 启动后端（Spring Boot）
6. 启动前端（Vue）
7. 登录管理端，在【AI模型配置】里填真实 API Key
```

到这里数据库就准备好了，项目可以正常跑起来。
