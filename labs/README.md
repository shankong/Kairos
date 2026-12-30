# Kairos 学习实验

在仓库根目录使用 JDK 21 和 Maven 运行下面的命令。实验有独立的 [pom.xml](pom.xml)，不依赖后端应用、MySQL 或项目的 `.env`。

## 计算缓存有效期

运行 [TTL 测试](src/test/java/com/kairos/labs/redis/TtlPracticeTest.java) 和 [示例程序](src/main/java/com/kairos/labs/redis/TtlPractice.java)。这一步无需启动 Redis。

```powershell
mvn -f labs/pom.xml test
java -cp labs/target/classes com.kairos.labs.redis.TtlPractice
```

假设活动在 04:00 UTC 结束，缓存在 05:00 UTC 到期。01:00 发布时还剩 14400 秒，03:30 首次购买时还剩 5400 秒。两次写入的截止时间相同。达到或超过截止时间时，程序拒绝设置有效期。

## 用独立 Redis 练习库存、商品信息和购买记录

1. 选一个空闲的本机端口。以下示例使用 Docker 启动一次性 Redis，端口为 16379。若启动失败，先解决端口冲突，避免连到已有实例。

   ```powershell
   docker run --rm -p 127.0.0.1:16379:6379 redis:7-alpine
   ```

2. 保留上面的终端，在另一个终端执行 [RedisStudyIT](src/test/java/com/kairos/labs/redis/RedisStudyIT.java)。如果改了宿主机端口，同步替换命令中的 16379。

   ```powershell
   mvn -f labs/pom.xml "-Dtest=RedisStudyIT" "-Dlab.redis.port=16379" test
   ```

3. 确认测试通过后，在启动容器的终端按 Ctrl+C 停止并移除临时实例。

实验只加载自己的 Spring 配置，连接 `127.0.0.1`，端口必须显式指定且不能为 6379。默认的 `mvn test` 会跳过这个集成实验。

观察三个断言。String 库存从 100 减至 99，Hash 能读回商品编号，同一用户第二次加入 Set 时返回 0。实验为每次运行生成唯一键前缀，设置 5 分钟过期时间，最后只删除本次创建的三个键。

## 保存自己的练习

本地草稿放到 `labs/playground/`。这个目录由 Git 忽略，也不在 Maven 编译范围内。要分享练习时，把整理后的示例放入 `src/main/java` 或 `src/test/java`，补充运行方式和预期结果。需要外部服务的练习使用 `*IT` 命名并显式运行。
