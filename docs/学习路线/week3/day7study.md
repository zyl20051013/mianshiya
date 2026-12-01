# 学习过程自己遇到的一些问题

## edct分布式协调者

### 通信协议：gRPC 与 Watch 机制

* **接口**：etcd 对外完全抛弃了 Zookeeper 那种私有的 Jute 协议，转而使用 **gRPC**（支持 HTTP/2 和 Protobuf）。这意味着 Java、Go、C++ 客户端都能极其方便地接入。
* **Watch（监听）**：这是 HotKey 架构里最依赖的功能。客户端可以 Watch 一个 Key 或一个前缀。etcd 保证**事件绝不丢失**（Reliable key monitoring which never silently drop events）。如果客户端断线重连，etcd 会根据客户端上次收到的 Revision，把中间漏掉的事件全部补发过去。
