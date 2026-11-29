# Day 3｜批量删除 + 前端多选

> ⏱ 约 4 小时
> 🎯 产出：后台能多选批量删题
> ✅ 验收：勾选 3 道题 → 批量删除 → 题库里的关联也没了

---

## 步骤 1｜先看"删"的三种语义（20 分钟）

| 操作 | 接口 | 删什么 | 不删什么 |
|---|---|---|---|
| 从题库移除 | `/questionBankQuestion/remove/batch` | 中间表记录 | 题目本身 |
| 批量删题目 | `/question/delete/batch` | 题目 + 它的所有关联 | — |
| 删单个关联 | `/questionBankQuestion/delete` | 一条中间表记录 | 题目本身 |

**最容易错的是第一个**：用户以为"从题库里删掉了题目"，其实题目还在题库列表里（别的题库还能看到）。所以前端文案要写清楚"移出题库"，不是"删除"。

---

## 步骤 2｜批量移除的实现（30 分钟）

打开 `QuestionBankQuestionController` 的 `/remove/batch`，到 Service 看 `batchRemoveQuestionsFromBank`。

思路很直接：

```java
// 一次 in 删除，不要循环
this.remove(new LambdaQueryWrapper<QuestionBankQuestion>()
        .eq(QuestionBankQuestion::getQuestionBankId, questionBankId)
        .in(QuestionBankQuestion::getQuestionId, questionIdList));
```

对比 Day 2 的"添加"，你会发现**删除简单得多**：不需要线程池、不需要分批。

为什么？因为删除只是一条 `DELETE ... WHERE id IN (...)`，没有"对象构建 + 事务提交"的开销，几千条一次就完了。

---

## 步骤 3｜批量删题目：看一个"朴素实现"（40 分钟，今天的考点）

打开 `service/impl/QuestionServiceImpl.java` 的 `batchDeleteQuestions`（约 338 行）：

```java
public void batchDeleteQuestions(List<Long> questionIdList) {
    ThrowUtils.throwIf(CollUtil.isEmpty(questionIdList), ErrorCode.PARAMS_ERROR, "要删除的题目列表不能为空");
    for (Long questionId : questionIdList) {
        boolean result = this.removeById(questionId);            // ① 一条 UPDATE
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "删除题目失败");

        LambdaQueryWrapper<QuestionBankQuestion> wrapper = Wrappers
                .lambdaQuery(QuestionBankQuestion.class)
                .eq(QuestionBankQuestion::getQuestionId, questionId);
        result = questionBankQuestionService.remove(wrapper);    // ② 再一条 DELETE
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "删除题目题库关联失败");
    }
}
```

**这是"没优化"的版本**：N 道题 = 2N 次 SQL。

删 1000 道题 = 2000 次数据库往返。这就是为什么大纲里说"批处理优化有 10 多种方案"——**这段代码就是用来给你优化的靶子**。

### 今天的动手题

把它改造成"2 次 SQL"：

```java
// 提示：逻辑删除用 removeByIds，关联用 in
this.removeByIds(questionIdList);
questionBankQuestionService.remove(new LambdaQueryWrapper<QuestionBankQuestion>()
        .in(QuestionBankQuestion::getQuestionId, questionIdList));
```

改完用 1000 条数据压一下，对比改造前后的耗时，**把两个数字记进笔记**——这就是简历上的量化素材。

> 注意：`removeByIds` 走的是逻辑删除（`update isDelete=1`），MyBatis-Plus 一条 SQL 就能批量更新。

---

## 步骤 4｜前端：多选怎么收集（40 分钟）

打开 `src/app/admin/question/page.tsx`，找 `rowSelection`：

```tsx
const [selectedRowKeys, setSelectedRowKeys] = useState<React.Key[]>([]);

<ProTable
  rowSelection={{
    selectedRowKeys,
    onChange: (keys) => setSelectedRowKeys(keys),
  }}
  ...
/>
```

`selectedRowKeys` 就是勾选行的 id 数组，**直接就是接口要的 `questionIdList`**。

> 坑：`rowKey` 必须配成 `"id"`（而不是默认的 `key`），否则 `selectedRowKeys` 拿到的是 undefined。第一周你在题库管理页见过同样的坑。

---

## 步骤 5｜前端：批量弹窗（40 分钟）

打开 `components/BatchAddQuestionsToBankModal.tsx` 和 `BatchRemoveQuestionsFromBankModal.tsx`，结构几乎一样：

```
父页面：勾选行 → 点"批量加入题库" → 弹窗打开，把 selectedRowKeys 传进去
弹窗：选一个题库 → 提交 → 调 /add/batch → onSuccess 关闭 + 刷新表格
```

父页面里大概是这样：

```tsx
<BatchAddQuestionsToBankModal
  visible={batchAddVisible}
  questionIdList={selectedRowKeys as number[]}
  onSubmit={() => {
    setBatchAddVisible(false);
    setSelectedRowKeys([]);        // 清空选择
    actionRef.current?.reload();   // 刷新表格
  }}
  onCancel={() => setBatchAddVisible(false)}
/>
```

三个细节：

1. **成功后要清空选择**，否则用户会重复提交
2. **要 `reload()`**，否则表格还是旧数据
3. 弹窗里的题库下拉框用 `listQuestionBankByPage` 拉数据，只显示前 N 条

---

## 步骤 6｜动手：完整走一遍（40 分钟）

1. 后台题目管理页，勾 3 道题
2. 点"批量加入题库"，选一个题库
3. 去前台看那个题库，3 道题都在
4. 回后台，勾同样 3 道题，点"批量移出题库"
5. 前台刷新，题目没了，但**题目管理页里题目还在** ← 这就是"移除"和"删除"的区别

---

## 步骤 7｜笔记（20 分钟）

| 记什么 | 内容 |
|---|---|
| 三种删除语义 | 移除关联 / 删题目 / 删单条 |
| 朴素 vs 优化 | 2N 次 SQL → 2 次 SQL，耗时从 __ ms → __ ms |
| 前端三件套 | `rowSelection` + 弹窗 + `reload` |

---

## 今日自测

1. "从题库移除"和"删除题目"有什么区别？各删哪张表？
2. 为什么删除不需要分批，而添加需要？
3. `removeByIds` 执行的是 DELETE 还是 UPDATE？为什么？
4. `selectedRowKeys` 是怎么来的？`rowKey` 配错会怎样？
5. 批量操作成功后，前端必须做哪两件事？

---

## 明天

把昨天那 2000 次 SQL 压到几次——批处理优化的 10 多种方案，一张表讲完。
