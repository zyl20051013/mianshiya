# Day 7｜HotKey 热 key 探测 + 复盘

> ⏱ 约 6 小时（周末）
> 🎯 产出：能讲清热 key 方案；完成第二阶段总结
> ✅ 验收：能回答"为什么不把所有数据都放本地缓存"

---

## 步骤 1｜先想 5 分钟

昨天的本地缓存有个问题：**我把所有题库都缓存到本地了**。

- 题库有 10 万个 → 每个实例都要占内存
- 数据一改 → 10 个实例的缓存全要失效，怎么通知？

**能不能只缓存"大家都在看的那几个"？**

这就是热 key 探测要解决的问题。

---

## 步骤 2｜什么是热 key（20 分钟）

某个 key 的访问量**远高于其他 key**，比如首页推荐的题库。

后果：

| 问题 | 说明 |
|---|---|
| 打爆单个 Redis 分片 | 集群里 key 落在同一个节点，那个节点 CPU 100% |
| 打爆数据库 | 缓存一失效，这个 key 的请求全打到库 |
| 本地缓存无效 | 如果只缓存"随机的一部分"，热 key 未必在里面 |

**思路**：先统计"谁是热 key"，再**只把热 key 放进本地缓存**。

---

## 步骤 3｜HotKey 的原理（40 分钟）

京东的 hotkey 方案，四步：

```
① 客户端上报：每次访问 key，异步上报一次（不阻塞业务）
        ↓
② 服务端（worker）统计：滑动窗口算 QPS
        ↓
③ 判定为热 key → 推送给所有客户端
        ↓
④ 客户端收到后，把这个 key 标记为"热"，之后走本地 Caffeine
```

关键设计：

- **上报是异步的**：不能因为统计拖慢业务
- **只推 key 名，不推数据**：客户端自己去查一次再缓存（避免推送大对象）
- **有 etcd 做协调**：存规则、做节点发现

---

## 步骤 4｜看项目里的集成（40 分钟）

### 4.1 依赖

```xml
<dependency>
    <groupId>com.jd.platform.hotkey</groupId>
    <artifactId>hotkey-client</artifactId>
    <version>0.0.4-SNAPSHOT</version>
    <scope>system</scope>
    <systemPath>${project.basedir}/lib/hotkey-client-0.0.4-SNAPSHOT.jar</systemPath>
</dependency>
```

`system` + 本地 jar，因为没发布到中央仓库。打包时要在 `spring-boot-maven-plugin` 里配 `includeSystemScope=true`（项目已经配了）。

### 4.2 启动配置

`config/HotKeyConfig.java`（注释状态）：

```java
@Configuration
@ConfigurationProperties(prefix = "hotkey")
public class HotKeyConfig {
    private String etcdServer = "http://127.0.0.1:2379";
    private String appName = "app";
    private int caffeineSize = 10000;      // 本地缓存容量
    private long pushPeriod = 1000L;       // 推送间隔

    @Bean
    public void initHotkey() {
        new ClientStarter.Builder()
                .setAppName(appName)
                .setCaffeineSize(caffeineSize)
                .setPushPeriod(pushPeriod)
                .setEtcdServer(etcdServer)
                .build()
                .startPipeline();
    }
}
```

### 4.3 业务里怎么用

`controller/QuestionBankController.getQuestionBankVOById`（注释掉的代码）：

```java
String key = "bank_detail_" + id;

// ① 是不是热 key？是的话先看本地缓存
if (JdHotKeyStore.isHotKey(key)) {
    Object cached = JdHotKeyStore.get(key);
    if (cached != null) return ResultUtils.success((QuestionBankVO) cached);
}

// ② 正常查库
QuestionBankVO vo = questionBankService.getQuestionBankVO(questionBank, request);

// ③ 只有热 key 才会真正写进本地缓存（非热 key 这行是空操作）
JdHotKeyStore.smartSet(key, vo);
```

**`smartSet` 是精髓**：业务代码不用判断"该不该缓存"，框架自己决定。

---

## 步骤 5｜要不要真跑起来（40 分钟，可选）

跑通需要三个东西：

| 组件 | 端口 | 说明 |
|---|---|---|
| etcd | 2379 | 协调 |
| hotkey dashboard | 8081 | 看板 |
| worker（服务端） | — | 统计热 key |

```powershell
docker run -d --name etcd -p 2379:2379 quay.io/coreos/etcd:v3.5.0 `
  /usr/local/bin/etcd --advertise-client-urls http://0.0.0.0:2379 `
  --listen-client-urls http://0.0.0.0:2379
```

**建议**：跑不通不要死磕。这一课的目标是"能讲清方案"，不是"跑通一个开源中间件"。

跑不通就这样收尾：

1. 打开 `HotKeyConfig`，讲清 4 个参数
2. 打开 `QuestionBankController` 里被注释的三段，讲清 `isHotKey / get / smartSet`
3. 用自己的话讲一遍"上报 → 统计 → 推送 → 本地缓存"

---

## 步骤 6｜对比：自己写的 Caffeine vs HotKey（30 分钟）

| | 自己写的 Caffeine | HotKey |
|---|---|---|
| 缓存什么 | 所有请求过的 | **只有热 key** |
| 内存 | 容易爆 | 可控（caffeineSize） |
| 一致性 | 每实例各存 | 同样各存，但只存少量 |
| 实现成本 | 低 | 高（要 etcd + worker） |
| 适用 | 数据量小、变化少 | **数据量大、有热点** |

**面试这么答**："我先用 Caffeine 做了本地缓存，但发现全量缓存内存不可控，后来引入 HotKey 只缓存热点 key。"

---

## 步骤 7｜第二阶段总结（60 分钟）

### 画一张"性能优化"的图

```
请求
 ↓
① 本地缓存（Caffeine / HotKey）       ← 微秒级
 ↓ miss
② Redis                              ← 毫秒级
 ↓ miss
③ MySQL（索引、分页、批量查询）         ← 十毫秒级
 ↓
④ 连接池（Druid）                     ← 控制并发上限
⑤ 批处理（分批 + 线程池 + rewrite）    ← 写入提速
```

### 这阶段你该能回答的问题

1. 1000 条数据怎么批量插入？为什么要分批？
2. `@Transactional` 同类调用为什么不生效？
3. 线程池和连接池什么关系？
4. 缓存穿透/击穿/雪崩怎么解？
5. 为什么用 HotKey 而不是全量本地缓存？

### 简历素材

- 针对批量导入场景，采用分批 + 线程池 + 小事务方案，将 1000 条关联数据的写入从 N 次往返优化为分批并发，接口耗时从 __ms 降至 __ms
- 基于 Caffeine 实现本地缓存并处理缓存穿透（空值缓存）与一致性（Cache Aside），题库详情接口 P95 从 __ms 降至 __ms
- 引入 HotKey 热 key 探测，仅对热点数据做本地缓存，避免全量缓存导致的内存膨胀

---

## 周验收（逐条打勾）

- [ ] 能画出批量接口的完整时序
- [ ] 能说出 `@Transactional` 失效的三种解法
- [ ] 线程池 5 个参数能解释清楚
- [ ] 亲手制造过一次连接池耗尽
- [ ] 能默写 Caffeine 的用法和"不能存 null"的绕过
- [ ] 能讲清 HotKey 四步原理
- [ ] 有一张自己测出来的性能对比表

---

## 至此，第二阶段真正结束了

| 阶段 | 状态 |
|---|---|
| 第一阶段：基础平台 | ✅ |
| 第二阶段（上）：日历 + ES | ✅ |
| 第二阶段（下）：批量 + 缓存 | ✅ 本周 |
| 第三阶段：安全与上线 | 待开始（手册已给） |

下一步就去做 `docs/学习路线/第三阶段-第四周/` 那份，记得用 `3de1c59` 这个快照。
