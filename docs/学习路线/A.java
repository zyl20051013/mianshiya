2026-11-29 15:43:17.044  INFO 29384 --- [  restartedMain] s.a.ScheduledAnnotationBeanPostProcessor : No TaskScheduler/ScheduledExecutorService bean found for scheduled processing
2026-11-29 15:43:17.049  INFO 29384 --- [  restartedMain] com.yupi.mianshiya.MainApplication       : Started MainApplication in 7.694 seconds (JVM running for 8.594)
Creating a new SqlSession
SqlSession [org.apache.ibatis.session.defaults.DefaultSqlSession@48883d39] was not registered for synchronization because synchronization is not active
JDBC Connection [ConnectionProxyImpl{connectedTime=2026-11-29 15:43:14.118, closeCount=0, lastValidateTimeMillis=2026-11-29 15:43:17.064}] will not be managed by Spring
==>  Preparing: select * from question where updateTime >= ?
==> Parameters: 2026-11-29 15:38:17.047(Timestamp)
<==      Total: 0
Closing non transactional SqlSession [org.apache.ibatis.session.defaults.DefaultSqlSession@48883d39]
2026-11-29 15:43:17.215  INFO 29384 --- [ool-10-thread-1] c.y.m.job.cycle.IncSyncQuestionToEs      : no inc question
2026-11-29 15:43:46.239  INFO 29384 --- [pool-5-thread-1] c.j.p.hotkey.client.etcd.EtcdStarter     : trying to connect to etcd and fetch worker info
2026-11-29 15:43:46.287  WARN 29384 --- [pool-5-thread-1] c.j.p.hotkey.client.etcd.EtcdStarter     : very important warn !!! workers ip info is null!!!
2026-11-29 15:43:46.287  INFO 29384 --- [pool-5-thread-1] c.j.p.hotkey.client.etcd.EtcdStarter     : worker info list is : [], now addresses is []
2026-11-29 15:44:15.421  INFO 29384 --- [0.0-8101-exec-1] o.a.c.c.C.[Tomcat].[localhost].[/api]    : Initializing Spring DispatcherServlet 'dispatcherServlet'
2026-11-29 15:44:15.421  INFO 29384 --- [0.0-8101-exec-1] o.s.web.servlet.DispatcherServlet        : Initializing Servlet 'dispatcherServlet'
2026-11-29 15:44:15.422  INFO 29384 --- [0.0-8101-exec-1] o.s.web.servlet.DispatcherServlet        : Completed initialization in 1 ms
2026-11-29 15:44:15.450  INFO 29384 --- [0.0-8101-exec-1] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: 6998e860-bd4e-4ac9-b09e-c25f33baaadc, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@6a9d202f]
Creating a new SqlSession
SqlSession [org.apache.ibatis.session.defaults.DefaultSqlSession@3112589] was not registered for synchronization because synchronization is not active
JDBC Connection [ConnectionProxyImpl{connectedTime=2026-11-29 15:43:14.118, closeCount=0, lastValidateTimeMillis=2026-11-29 15:44:15.461}] will not be managed by Spring
==>  Preparing: SELECT id,title,description,picture,userId,editTime,createTime,updateTime,isDelete FROM question_bank WHERE id=? AND isDelete=0
==> Parameters: 2118998497820672002(Long)
<==    Columns: id, title, description, picture, userId, editTime, createTime, updateTime, isDelete
<==        Row: 2118998497820672002, Java 基础, <<BLOB>>, https://www.mianshiya.com/logo.png, 2118994531124772865, 2026-11-07 17:26:25, 2026-11-07 17:26:25, 2026-11-21 21:42:05, 0
<==      Total: 1
Closing non transactional SqlSession [org.apache.ibatis.session.defaults.DefaultSqlSession@3112589]
Creating a new SqlSession
SqlSession [org.apache.ibatis.session.defaults.DefaultSqlSession@5f9dd42e] was not registered for synchronization because synchronization is not active
JDBC Connection [ConnectionProxyImpl{connectedTime=2026-11-29 15:43:14.118, closeCount=0, lastValidateTimeMillis=2026-11-29 15:44:15.461}] will not be managed by Spring
==>  Preparing: SELECT id,userAccount,userPassword,unionId,mpOpenId,userName,userAvatar,userProfile,userRole,editTime,createTime,updateTime,isDelete FROM user WHERE id=? AND isDelete=0
==> Parameters: 2118994531124772865(Long)
<==    Columns: id, userAccount, userPassword, unionId, mpOpenId, userName, userAvatar, userProfile, userRole, editTime, createTime, updateTime, isDelete
<==        Row: 2118994531124772865, admin, b0dd3697a192885d7c055db46155b26a, null, null, null, null, null, admin, 2026-11-07 17:10:39, 2026-11-07 17:10:39, 2026-11-07 17:15:11, 0
<==      Total: 1
Closing non transactional SqlSession [org.apache.ibatis.session.defaults.DefaultSqlSession@5f9dd42e]
2026-11-29 15:44:15.483  INFO 29384 --- [0.0-8101-exec-1] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: 6998e860-bd4e-4ac9-b09e-c25f33baaadc, cost: 33ms
2026-11-29 15:44:15.521  INFO 29384 --- [0.0-8101-exec-4] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: 9d1d0494-bf97-4647-b04b-89cf52b92a69, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@3240bd25]
2026-11-29 15:44:15.521  INFO 29384 --- [0.0-8101-exec-4] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: 9d1d0494-bf97-4647-b04b-89cf52b92a69, cost: 0ms
2026-11-29 15:44:15.532  INFO 29384 --- [0.0-8101-exec-8] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: b69ff680-ddb1-4dfc-b35a-c492f7f6ec32, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@2376a82c]
2026-11-29 15:44:15.532  INFO 29384 --- [0.0-8101-exec-8] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: b69ff680-ddb1-4dfc-b35a-c492f7f6ec32, cost: 0ms
2026-11-29 15:44:15.541  INFO 29384 --- [0.0-8101-exec-2] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: 96b26402-dd83-4264-b685-2894d67f2497, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@598832c7]
2026-11-29 15:44:15.541  INFO 29384 --- [0.0-8101-exec-2] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: 96b26402-dd83-4264-b685-2894d67f2497, cost: 0ms
2026-11-29 15:44:15.551  INFO 29384 --- [0.0-8101-exec-5] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: 794ee797-69f8-45c9-9beb-f2ba6f255172, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@63100909]
2026-11-29 15:44:15.551  INFO 29384 --- [0.0-8101-exec-5] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: 794ee797-69f8-45c9-9beb-f2ba6f255172, cost: 0ms
2026-11-29 15:44:15.561  INFO 29384 --- [0.0-8101-exec-6] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: acab4684-b665-41bc-a6b0-a61b1de426a5, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@524bde4]
2026-11-29 15:44:15.561  INFO 29384 --- [0.0-8101-exec-6] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: acab4684-b665-41bc-a6b0-a61b1de426a5, cost: 0ms
2026-11-29 15:44:15.573  INFO 29384 --- [0.0-8101-exec-4] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: b3d483de-1eac-4b17-bb6b-61155b1af103, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@3c87551d]
2026-11-29 15:44:15.573  INFO 29384 --- [0.0-8101-exec-4] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: b3d483de-1eac-4b17-bb6b-61155b1af103, cost: 0ms
2026-11-29 15:44:15.584  INFO 29384 --- [0.0-8101-exec-8] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: ec3ed18d-7c8c-4fbb-9c57-6e842900e68a, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@2db15232]
2026-11-29 15:44:15.584  INFO 29384 --- [0.0-8101-exec-8] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: ec3ed18d-7c8c-4fbb-9c57-6e842900e68a, cost: 0ms
2026-11-29 15:44:15.594  INFO 29384 --- [0.0-8101-exec-2] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: 253e3b15-5a4e-45fa-b963-75e9a642d1b0, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@574fd786]
2026-11-29 15:44:15.594  INFO 29384 --- [0.0-8101-exec-2] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: 253e3b15-5a4e-45fa-b963-75e9a642d1b0, cost: 0ms
2026-11-29 15:44:15.605  INFO 29384 --- [0.0-8101-exec-5] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: 9e354e65-44d2-45db-8b3a-e16773a0b063, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@6dd7eb1b]
2026-11-29 15:44:15.605  INFO 29384 --- [0.0-8101-exec-5] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: 9e354e65-44d2-45db-8b3a-e16773a0b063, cost: 0ms
2026-11-29 15:44:15.615  INFO 29384 --- [0.0-8101-exec-6] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: 978fabfa-1e5f-463d-b3d5-dce65ca1ed5e, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@be35330]
2026-11-29 15:44:15.615  INFO 29384 --- [0.0-8101-exec-6] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: 978fabfa-1e5f-463d-b3d5-dce65ca1ed5e, cost: 0ms
2026-11-29 15:44:15.625  INFO 29384 --- [0.0-8101-exec-4] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: fcf38f95-e376-4a66-916b-c825109a1192, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@38b8d655]
2026-11-29 15:44:15.625  INFO 29384 --- [0.0-8101-exec-4] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: fcf38f95-e376-4a66-916b-c825109a1192, cost: 0ms
2026-11-29 15:44:15.635  INFO 29384 --- [0.0-8101-exec-8] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: 49590f37-19ed-4c20-96ab-6badd89e57ad, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@298ec35c]
2026-11-29 15:44:15.635  INFO 29384 --- [0.0-8101-exec-8] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: 49590f37-19ed-4c20-96ab-6badd89e57ad, cost: 0ms
2026-11-29 15:44:15.646  INFO 29384 --- [0.0-8101-exec-2] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: fab3c68a-b564-4be1-af56-5ecfab19af71, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@537059b7]
2026-11-29 15:44:15.646  INFO 29384 --- [0.0-8101-exec-2] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: fab3c68a-b564-4be1-af56-5ecfab19af71, cost: 0ms
2026-11-29 15:44:15.657  INFO 29384 --- [0.0-8101-exec-5] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: 7297a709-f027-483a-8a65-5632d23fbc8a, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@69e86279]
2026-11-29 15:44:15.657  INFO 29384 --- [0.0-8101-exec-5] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: 7297a709-f027-483a-8a65-5632d23fbc8a, cost: 0ms
2026-11-29 15:44:15.667  INFO 29384 --- [0.0-8101-exec-6] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: 6731e3f1-b0a2-41b2-a90a-ec41d4887d22, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@6ab50629]
2026-11-29 15:44:15.667  INFO 29384 --- [0.0-8101-exec-6] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: 6731e3f1-b0a2-41b2-a90a-ec41d4887d22, cost: 0ms
2026-11-29 15:44:15.679  INFO 29384 --- [0.0-8101-exec-4] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: 6eb265bf-ff39-45b5-815a-fad9b7accd7f, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@7dba5f26]
2026-11-29 15:44:15.679  INFO 29384 --- [0.0-8101-exec-4] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: 6eb265bf-ff39-45b5-815a-fad9b7accd7f, cost: 0ms
2026-11-29 15:44:15.689  INFO 29384 --- [0.0-8101-exec-8] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: de63a872-dadb-41ad-a01d-a70465b6dffd, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@6c8c5809]
2026-11-29 15:44:15.689  INFO 29384 --- [0.0-8101-exec-8] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: de63a872-dadb-41ad-a01d-a70465b6dffd, cost: 0ms
2026-11-29 15:44:15.699  INFO 29384 --- [0.0-8101-exec-2] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: f9694fd8-9638-4a15-9d19-a38dabce00e8, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@1672ddbd]
2026-11-29 15:44:15.699  INFO 29384 --- [0.0-8101-exec-2] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: f9694fd8-9638-4a15-9d19-a38dabce00e8, cost: 0ms
2026-11-29 15:44:15.708  INFO 29384 --- [0.0-8101-exec-5] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: cbe6ce9d-3560-490e-ab9e-d45d059df09e, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@2ceae120]
2026-11-29 15:44:15.708  INFO 29384 --- [0.0-8101-exec-5] com.yupi.mianshiya.aop.LogInterceptor    : request end, id: cbe6ce9d-3560-490e-ab9e-d45d059df09e, cost: 0ms
2026-11-29 15:44:15.718  INFO 29384 --- [0.0-8101-exec-6] com.yupi.mianshiya.aop.LogInterceptor    : request start，id: 9326967b-a3b5-4f92-8e71-bb0945f76f33, path: /api/questionBank/get/vo, ip: 0:0:0:0:0:0:0:1, params: [2118998497820672002, org.springframework.session.web.http.SessionRepositoryFilter$SessionRepositoryRequestWrapper@40b3db81]
2026