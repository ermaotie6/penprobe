# 原始触点采样格式（v0.5-debug）

采样为**手动开启、限时、可见**的调试记录，只在预览或试画运行中生效。
文件写在平板 `/data/local/tmp/penprobe-debug/`，由 `scripts/pull.sh` 取回到 `captures/`（已加入 .gitignore，不入库）。

- 预览：最多 60 秒；试画：最多 120 秒；超过上限或停止/切出目标即结束。
- 上限到达、停止、切出画世界、丢帧、异常都会写入 `X` 行和 `#end` 页脚，`truncated=1` 表示数据被截断。
- 只记录触点的时间、坐标、接触长轴和 Filter 决策，不记录截图、屏幕内容或键入文字。

## 行类型（TAB 分隔，UTF-8）

| 标记 | 字段 | 含义 |
|---|---|---|
| `#meta` | key=value 列表 | 版本、模式、屏幕尺寸、防误触区、断续接开关、设备节点、时长上限 |
| `E` | proc_ms, kern_us, type, code, value | 一条原始 input_event。proc_ms 为处理时刻（SystemClock.uptimeMillis），kern_us 为内核事件时间戳（微秒） |
| `T` | proc_ms | 轮询超时心跳，用于触发 Filter.expire（与 Pen 一致） |
| `M` | proc_ms, kind, slot, a, b | Filter 决策：`start` 落笔、`block` 大触点、`cut` 笔触转大、`zone` 防误触区拦截、`second` 伴随触点、`edge` 超出区域、`bridge` 断触待续、`join` 续接、`unjoin` 续接失败、`expire` 超时、`up` 抬笔 |
| `O` | proc_ms, action, x, y, result | 发送给系统的动作（0 落笔 1 抬笔 2 移动）。result：0 已注入，1 预览未注入，2 注入失败，3 焦点丢失 |
| `X` | proc_ms, reason | 结束原因：`stop` `time` `size` `focus` `error:...` |
| `#end` | lines, truncated, reason | 文件结束标记，没有它说明文件不完整 |

`kind` 名称与 `Filter.mark()` 调用一一对应；`O` 的 x、y 使用 Java `Float.toString` 完整精度，供逐条比对。

## 离线回放

```
bash scripts/test.sh                      # 自动化回归（无需设备）
java -cp .build/test-out local.pad.penprobe.Replay captures/x.tsv          # 按记录参数回放并与设备记录比对
bash scripts/analyze.sh captures/x.tsv    # 回放 + 断续接/续接距离/长轴阈值/内核时钟的小型参数扫描
```

回放与 Pen 一样按**处理时刻**驱动 Filter；`--clock kernel` 改用内核时间戳推进，用于对比两种时钟的差异。
参数覆盖：`--bridge-ms`、`--join-px`、`--large-major`、`--large-frames`、`--zone-w`、`--zone-h`、`--bridge 0|1`。
默认参数与记录一致时，回放结果必须与设备记录逐条相同（`consistency: replay == device record`）；参数变化后的差异即为调参影响。
