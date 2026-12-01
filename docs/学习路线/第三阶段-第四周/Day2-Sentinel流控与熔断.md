# Day 2｜Sentinel 流控与熔断：先保护自己

> ⏱ 约 4 小时
> 🎯 产出：接口被限流、能看到降级返回
> ✅ 验收：连续请求 10 次，第 3 次开始返回"系统压力过大"

---

## 步骤 1｜先想 5 分钟

两个场景，区别在哪？

- **A**：你的接口突然被脚本狂刷，数据库扛不住了 → 你要**挡住一部分请求**
- **B**：你的服务依赖的下游（比如 ES）变慢/挂了 → 你要**暂时不调用它**

A 叫**限流**，B 叫**熔断**。

一句话：**限流是"不让请求进来"，熔断是"不往下游发请求"。**

---

## 步骤 2｜认识 Sentinel 的三组概念（25 分钟）

### 流控的三个维度

| 维度 | 说明 |
|---|---|
| QPS | 每秒请求数（最常用） |
| 线程数 | 同时处理的线程数（适合慢接口） |
| 关联 / 链路 | A 接口忙时限制 B；或只统计某条调用链 |

### 流控的三种效果

| 效果 | 行为 |
|---|---|
| 快速失败 | 超了就直接拒绝（默认） |
| Warm Up | 冷启动，阈值从 1/3 慢慢升到设定值 |
| 排队等待 | 匀速放行，超时的丢弃 |

### 熔断的三种策略

| 策略 | 触发条件 |
|---|---|
| 慢调用比例 | 超过 N 毫秒的请求占比 > 阈值 |
| 异常比例 | 异常请求占比 > 阈值 |
| 异常数 | 异常数量 > 阈值 |

熔断后进入**半开状态**：放几个请求试探，成功就恢复，失败继续熔断。

---

## 步骤 3｜看代码：注解式接入（30 分钟）

打开 `controller/QuestionBankController.java` 第 216 行附近：

```java
@PostMapping("/list/page/vo")
@SentinelResource(value = SentinelConstant.listQuestionBankVOByPage,
        blockHandler = "handleBlockException",
        fallback = "handleFallback")
public BaseResponse<Page<QuestionBankVO>> listQuestionBankVOByPage(...)
```

再看两个处理方法（同一个类里）：

```java
// 被"限流/熔断规则"拦下时走这里
public BaseResponse<...> handleBlockException(..., BlockException ex) {
    if (ex instanceof DegradeException) {
        return handleFallback(..., ex);
    }
    return ResultUtils.error(ErrorCode.SYSTEM_ERROR, "系统压力过大，请耐心等待");
}

// 业务代码抛异常时走这里
public BaseResponse<...> handleFallback(..., Throwable ex) {
    return ResultUtils.success(null);
}
```

### 这两个方法必须分清（面试常问）

| | `blockHandler` | `fallback` |
|---|---|---|
| 什么时候触发 | **被 Sentinel 规则拦截** | **业务代码抛异常** |
| 参数 | 必须多一个 `BlockException` | 必须多一个 `Throwable` |
| 返回值 | 必须和原方法一致 | 必须和原方法一致 |
| 作用 | 限流/熔断的兜底 | 业务失败的兜底 |

**签名规则**：除了多出的那个异常参数，其余参数必须和原方法**完全一致**（顺序、类型）。

---

## 步骤 4｜在控制台加一条流控规则（30 分钟）

1. 打开 <http://localhost:8858>，左侧点 `mianshiya-next-backend`
2. 点「簇点链路」，找到 `listQuestionBankVOByPage`
3. 点右侧「+流控」
4. 填：

| 字段 | 值 |
|---|---|
| 阈值类型 | QPS |
| 单机阈值 | 2 |
| 流控模式 | 直接 |
| 流控效果 | 快速失败 |

5. 保存

---

## 步骤 5｜压测，看效果（30 分钟）

接口是 POST，在 PowerShell 里循环请求：

```powershell
'{"pageSize":5}' | Set-Content -Encoding utf8 "$env:TEMP\q.json"

1..10 | ForEach-Object {
  $r = curl.exe -s -X POST "http://localhost:8101/api/questionBank/list/page/vo" `
    -H "Content-Type: application/json" --data-binary "@$env:TEMP\q.json"
  Write-Output "$_ => $($r.Substring(0, [Math]::Min(80, $r.Length)))"
}
```

**验收**：前 2 次正常返回 `code:0`，从第 3 次开始出现：

```json
{"code":50000,"message":"系统压力过大，请耐心等待"}
```

回到控制台「实时监控」，能看到 QPS 曲线和拒绝数。

---

## 步骤 6｜再试熔断（30 分钟）

熔断要"有慢请求或异常"才会触发，最直观的做法是在控制台加一条**异常比例**规则：

| 字段 | 值 |
|---|---|
| 熔断策略 | 异常比例 |
| 比例阈值 | 0.1（10%） |
| 熔断时长 | 10 秒 |
| 最小请求数 | 2 |
| 统计时长 | 10 秒 |

然后故意让接口报错（比如传一个导致 40000 的参数），连续几次后，后续请求会被直接拒绝——这就是熔断。

> 观察日志/控制台：熔断期间请求根本没进 Controller，直接走 `blockHandler`。

---

## 步骤 7｜对照代码里的默认规则（25 分钟）

打开 `sentinel/SentinelRulesManager.java`：

- `initFlowRules()`：给 `listQuestionVOByPage` 配了 **60 次/60 秒**的热点参数限流（明天讲）
- `initDegradeRules()`：慢调用比例 20%、异常比例 10%，统计窗口 30 秒

**注意**：这些规则是**代码里写死加载**的，不是控制台配的。这带来一个经典问题——重启就没了 / 控制台改了代码不认。

这就是 Day 3 的"规则持久化"要解决的问题。

---

## 卡住了看这里

| 现象 | 原因 | 解决 |
|---|---|---|
| 控制台没有这个资源 | 还没请求过 | 先调一次接口 |
| 规则加了不生效 | 应用不在线 / 规则加在别的资源上 | 看「簇点链路」里的名字是否一致 |
| 全部被拒 | 阈值填成了 0 | 改成 2 |
| `blockHandler` 没被调用 | 方法签名不匹配 | 参数除了 BlockException 必须和原方法一致 |
| 压测没触发 | 循环太快/太慢，QPS 没到 2 | 用 `Start-Sleep -Milliseconds 100` 控制节奏 |

---

## 今日自测

1. 限流和熔断的区别是什么？
2. `blockHandler` 和 `fallback` 分别什么时候触发？
3. 熔断后为什么要有"半开"状态？
4. 控制台配的规则为什么重启就丢？
5. 为什么用 `-d @文件` 而不是内联 JSON？

---

## 明天

一种更狠的限流：**按 IP 限流**——同一个接口，别人能刷，你刷就 429。
