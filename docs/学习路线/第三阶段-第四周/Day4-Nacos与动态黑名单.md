# Day 4｜Nacos 动态黑名单 + 布隆过滤器

> ⏱ 约 4 小时
> 🎯 产出：不重启，把自己 IP 拉黑
> ✅ 验收：改完配置 1~2 秒后，请求被拦在 Filter 层

---

## 步骤 1｜先想 5 分钟

你要封掉一个恶意 IP。用代码写死的话：

```java
if (ip.equals("1.2.3.4")) return;   // 每次都要改代码、打包、重启
```

被封的人换 IP 就失效，而且重启期间线上抖动。

**要求是：配置改了，1 秒内生效，不重启。** —— 这就是配置中心存在的意义。

---

## 步骤 2｜Nacos 的三个概念（20 分钟）

| 概念 | 作用 | 本项目 |
|---|---|---|
| namespace | 环境隔离（dev/test/prod） | 默认 public |
| group | 业务分组 | `DEFAULT_GROUP` |
| dataId | 配置文件名 | `mianshiya` |

三者的组合唯一确定一份配置。

---

## 步骤 3｜建配置（15 分钟）

Nacos 控制台 → 配置管理 → 配置列表 → 「+」

| 字段 | 值 |
|---|---|
| Data ID | `mianshiya` |
| Group | `DEFAULT_GROUP` |
| 格式 | YAML |
| 内容 | 见下 |

```yaml
blackIpList:
  - 192.168.1.100
```

先随便填一个不存在的 IP，等会儿改成你自己的。

---

## 步骤 4｜读代码：配置怎么被读到（40 分钟）

打开 `blackfilter/NacosListener.java`，核心就三句：

```java
@Component   // 3de1c59 里是打开的；16d82bb 为了部署把它注释了
public class NacosListener implements InitializingBean {

    @NacosInjected
    private ConfigService configService;

    @Value("${nacos.config.data-id}")
    private String dataId;

    @Override
    public void afterPropertiesSet() throws Exception {
        // ① 拉一次 + 注册监听（合二为一）
        String config = configService.getConfigAndSignListener(dataId, group, 3000L, new Listener() {
            @Override
            public void receiveConfigInfo(String configInfo) {
                // ③ 配置变了 → 重建黑名单
                BlackIpUtils.rebuildBlackIp(configInfo);
            }
            @Override
            public Executor getExecutor() {
                return executorService;   // ② 用单线程池异步处理，不阻塞 Nacos 回调线程
            }
        });
        // ④ 启动时先按当前配置初始化一次
        BlackIpUtils.rebuildBlackIp(config);
    }
}
```

四个细节，全是面试点：

1. **`getConfigAndSignListener`** = "拉一次 + 订阅后续变化"，避免"启动时没数据，要等第一次变更"
2. **`getExecutor()` 返回线程池**：Nacos 回调线程不能干重活，重建布隆放异步
3. **`Listener` 是接口，用匿名内部类或 lambda**
4. **启动时还要手动 `rebuild` 一次**，因为监听器不保证触发首次

---

## 步骤 5｜布隆过滤器（40 分钟，今天最硬的部分）

### 为什么不用 `Set<String>`

黑名单可能几十万 IP。`HashSet<String>` 每个 IP 大约占 50 字节 → 几十 MB，还要 GC。

### 布隆过滤器怎么做的

```
一个位数组 + 3 个哈希函数：

add("1.2.3.4"):
  hash1 → 位置 3  置 1
  hash2 → 位置 17 置 1
  hash3 → 位置 91 置 1

判断 "1.2.3.4" 在不在：
  三个位置全为 1 → "可能存在"
  任意一个为 0   → "一定不存在"
```

**一句话：判断"不存在"绝对准确，判断"存在"可能是误判。**

| 特性 | 说明 |
|---|---|
| 空间 | 10 万条 IP 约 120 KB（比 HashSet 小几百倍） |
| 查询 | O(k)，k = 哈希函数个数，极快 |
| 误判 | 有假阳性（false positive），没有假阴性 |
| 删除 | **不支持**（共享位，删一个会影响别人） |

### 项目里的实现

`blackfilter/BlackIpUtils.java`：

```java
// 静态变量：所有请求共享一个布隆过滤器
private static BitMapBloomFilter bloomFilter = new BitMapBloomFilter(100);

public static boolean isBlackIp(String ip) {
    return bloomFilter.contains(ip);
}

public static void rebuildBlackIp(String configInfo) {
    // 解析 YAML → 拿到 blackIpList
    // 新建一个布隆过滤器，把 IP 全加进去
    BitMapBloomFilter newFilter = new BitMapBloomFilter(958506);
    for (String ip : blackIpList) newFilter.add(ip);
    // 用新对象整体替换（不是清空重建）
    bloomFilter = newFilter;
}
```

三个设计点：

1. **整体替换而不是清空**：`synchronized` 块里换引用，读请求永远看到一个完整对象，不会读到"重建到一半"的状态
2. **构造参数 958506**：位图大小，按预期 IP 规模估的；`100` 是兜底的小容量
3. **不支持删除** → 所以每次全量重建。这也是为什么配置里给的是**完整列表**而不是"新增/删除某条"

---

## 步骤 6｜读代码：Filter 怎么拦（30 分钟）

`blackfilter/BlackIpFilter.java`：

```java
@WebFilter(urlPatterns = "/*", filterName = "blackIpFilter")
public class BlackIpFilter implements Filter {
    public void doFilter(...) {
        String ip = NetUtils.getIpAddress((HttpServletRequest) servletRequest);
        if (BlackIpUtils.isBlackIp(ip)) {
            servletResponse.setContentType("text/json;charset=UTF-8");
            servletResponse.getWriter().write("{\"errorCode\":\"-1\",\"errorMsg\":\"黑名单IP，禁止访问\"}");
            return;                      // 不放行
        }
        filterChain.doFilter(servletRequest, servletResponse);
    }
}
```

两个点：

- `@WebFilter` 要被扫描到，`MainApplication` 上必须有 **`@ServletComponentScan`**（3de1c59 里有）
- Filter 在 **DispatcherServlet 之前**执行，所以拦得比 Controller、比拦截器都早

---

## 步骤 7｜验证（40 分钟）

1. **先确认你的 IP**：访问 <http://localhost:8101/api/questionBank/count>，看后端日志里打印的客户端 IP；或者临时在 Filter 里 `log.info(ip)`。
   本机访问常常是 `0:0:0:0:0:0:0:1`（IPv6）而不是 `127.0.0.1`，别填错。
2. Nacos 控制台把配置改成：

```yaml
blackIpList:
  - 0:0:0:0:0:0:0:1
```

3. 点「发布」，等 1~2 秒（看后端日志 `监听到配置信息变化`）
4. 再刷新页面 → 应该看到：

```json
{"errorCode":"-1","errorMsg":"黑名单IP，禁止访问"}
```

5. 把配置改回空列表，再刷新 → 恢复

**这一步做完，你就真正理解"配置中心"的价值了。**

---

## 卡住了看这里

| 现象 | 原因 | 解决 |
|---|---|---|
| 改了配置没反应 | `NacosListener` 的 `@Component` 被注释 | 打开它 |
| 日志没有"监听到配置信息变化" | dataId/group 对不上 | 和 yml 里的 `nacos.config` 对照 |
| 加了 IP 还是能访问 | IP 填错（IPv6 vs IPv4） | 日志里打印真实的 ip |
| 整个服务都打不开 | 把自己 IP 拉黑了 | 改 Nacos 配置（Nacos 本身不受影响） |
| Filter 完全不生效 | 缺 `@ServletComponentScan` | 加到 MainApplication |

---

## 今日自测

1. 布隆过滤器为什么"判断不存在一定准，判断存在不一定准"？
2. 为什么它不支持删除？项目怎么绕过这个限制？
3. 为什么重建时要 `new` 一个新对象再替换，而不是 `clear()`？
4. Filter 和 Interceptor 谁先执行？
5. `getConfigAndSignListener` 比 `getConfig + addListener` 好在哪？

---

## 明天

把登录体系整个换掉——从 Session 换成 token，这将是这周改动最大的一天。
