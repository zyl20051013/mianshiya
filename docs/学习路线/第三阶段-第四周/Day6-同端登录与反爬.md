# Day 6｜同端登录冲突 + 分级反爬虫

> ⏱ 约 4 小时
> 🎯 产出：一个账号两端互踢；刷接口 20 次被封号
> ✅ 验收：脚本刷 20 次后，接口返回"访问次数过多，已被封号"

---

## 第一部分：同端登录冲突

### 步骤 1｜先想 5 分钟

**场景**：你的账号在别人电脑上登录了，你想把他踢下去。

**需求**：同一个账号，在**同一种设备**上只能有一处登录；不同设备（手机 / 电脑）可以共存。

"同端"这个词的关键在"端"——所以登录时必须记录**设备**。

---

### 步骤 2｜读实现（30 分钟）

`satoken/DeviceUtils.java`：从 User-Agent 解析设备

```java
String userAgentStr = request.getHeader("User-Agent");
UserAgent userAgent = UserAgentUtil.parse(userAgentStr);   // Hutool

String device = "pc";                                        // 默认电脑
if (isMiniProgram(userAgentStr)) device = "miniProgram";     // 微信小程序
else if (isPad(userAgentStr))    device = "pad";             // iPad / 安卓平板
else if (userAgent.isMobile())   device = "mobile";          // 手机
return device;
```

登录时把它传给 Sa-Token：

```java
StpUtil.login(user.getId(), DeviceUtils.getRequestDevice(request));
```

再配合配置：

```yaml
sa-token:
  is-concurrent: false   # 同一账号同一设备，不允许并发登录
```

---

### 步骤 3｜验证（40 分钟）

1. 用 Chrome 登录，记住当前页面
2. **换一个"设备"**：用 Edge 的开发者工具把 UA 改成手机（或直接用手机浏览器）登录同一个账号
3. 回到 Chrome，随便点一个需要登录的接口 → 提示未登录

因为 `device` 不同（pc vs mobile），两个可以共存；但如果两个都是 pc，后登录的会把先登录的踢下线。

**验收结论**：

| 场景 | 结果 |
|---|---|
| 电脑 + 手机 | 共存 ✅ |
| 电脑 + 电脑 | 后登录挤掉先登录 ✅ |

---

### 步骤 4｜想一个问题

**问**：为什么不用 IP 判断"同端"？

**答**：同一个 WiFi 下所有设备 IP 相同，会把家人/同事误伤；而且手机切换网络 IP 就变了。**设备标识（UA）比 IP 稳定。**

---

## 第二部分：分级反爬虫

### 步骤 5｜先想 5 分钟

爬虫的特征：**同一个账号，短时间大量请求**。

要求：不能一上来就封（可能只是用户手快），要**分级**：

```
第 1 级：正常
第 2 级：1 分钟内超过 10 次 → 警告
第 3 级：1 分钟内超过 20 次 → 踢下线 + 封号
```

---

### 步骤 6｜读计数器（40 分钟，重点）

`manager/CounterManager.java`：

```java
// ① 按时间片生成 key：同一分钟内的请求落到同一个 key
long timeFactor = Instant.now().getEpochSecond() / timeInterval / 60;   // 分钟粒度
String redisKey = key + ":" + timeFactor;

// ② 用 Lua 保证"判断存在 + 自增 + 首次设过期"是原子的
String lua = "if redis.call('exists', KEYS[1]) == 1 then " +
             "  return redis.call('incr', KEYS[1]); " +
             "else " +
             "  redis.call('set', KEYS[1], 1); " +
             "  redis.call('expire', KEYS[1], ARGV[1]); " +
             "  return 1; " +
             "end";
```

**为什么非要 Lua？**

如果不原子，会出现两种错：

| 错法 | 后果 |
|---|---|
| 先 `INCR` 再 `EXPIRE`，中间挂了 | key 永不过期，计数只增不减 → 用户被永久封 |
| 先 `GET` 再 `SET` | 并发下丢计数，限流形同虚设 |

Lua 在 Redis 里是**单线程原子执行**，一段脚本要么全做，要么全不做。

---

### 步骤 7｜读反爬逻辑（30 分钟）

`controller/QuestionController.java` 的 `crawlerDetect`：

```java
private void crawlerDetect(long loginUserId) {
    final int WARN_COUNT = 10;    // 10 次警告
    final int BAN_COUNT = 20;     // 20 次封号

    String key = String.format("user:access:%s", loginUserId);
    // 统计 1 分钟内访问次数，key 180 秒后过期
    long count = counterManager.incrAndGetCounter(key, 1, TimeUnit.MINUTES, 180);

    if (count > BAN_COUNT) {
        StpUtil.kickout(loginUserId);            // 踢下线
        User updateUser = new User();
        updateUser.setId(loginUserId);
        updateUser.setUserRole("ban");           // 封号（改数据库）
        userService.updateById(updateUser);
        throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "访问次数过多，已被封号");
    }
    if (count == WARN_COUNT) {
        throw new BusinessException(110, "警告：访问太频繁");   // 只是警告，不封
    }
}
```

三个设计点：

1. **`count == WARN_COUNT` 用等号**：只在第 10 次时警告一次，不是每次都警告
2. **先踢下线再封号**：踢人立即生效，封号是持久化（下次登录也进不来）
3. **key 按用户 id**：登录用户更准；未登录才用 IP

---

### 步骤 8｜验证（40 分钟）

先确认 `listQuestionVOByPage` 里调了 `crawlerDetect`（搜一下调用点），然后：

```powershell
$cookie = "把你的 mianshiya=xxx 粘这里"
1..25 | ForEach-Object {
  $r = curl.exe -s -X POST "http://localhost:8101/api/question/list/page/vo" `
    -H "Content-Type: application/json" -H "Cookie: $cookie" `
    --data-binary "@$env:TEMP\q.json"
  Write-Output "$_ => $($r.Substring(0,[Math]::Min(60,$r.Length)))"
}
```

**预期**：

- 第 10 次：返回 `110` + "警告：访问太频繁"
- 第 21 次起：返回 `40101` + "访问次数过多，已被封号"

然后去数据库看：

```sql
select id, userAccount, userRole from user where id = 1;
-- userRole 变成 'ban'
```

**测完记得改回来**：

```sql
update user set userRole = 'admin' where id = 1;
```

---

### 步骤 9｜分级策略总结（面试直接背）

| 级别 | 手段 | 触发 | 成本 |
|---|---|---|---|
| 1 | 参数限制 | `pageSize > 200` 直接拒 | 0 |
| 2 | 频率统计 | 1 分钟 10 次告警 | 1 次 Redis |
| 3 | 封号 | 1 分钟 20 次踢人 + ban | 1 次 Redis + 1 次 DB |

**为什么是三级而不是直接封**：误伤成本高。正常用户偶尔手快，不该被封。

---

## 今日自测

1. "同端"的"端"是怎么判断的？为什么不按 IP？
2. `is-concurrent: false` 和 `is-share` 组合起来是什么效果？
3. 计数为什么要用 Lua？不用会出什么问题？
4. Redis key 里为什么要带时间片（`timeFactor`）？
5. 为什么警告用 `count == 10` 而不是 `count >= 10`？

---

## 明天

最后一课：怎么让这个项目真正跑在服务器上，以及"上线时该关掉什么"。
