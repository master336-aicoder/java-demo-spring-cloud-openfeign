"""生成 Spring Cloud OpenFeign 博客的架构配图。"""
import os
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.patches import FancyBboxPatch, FancyArrowPatch, Circle
import matplotlib.patches as mpatches

plt.rcParams["font.sans-serif"] = ["Microsoft YaHei", "SimHei"]
plt.rcParams["axes.unicode_minus"] = False
plt.rcParams["figure.dpi"] = 130
plt.rcParams["savefig.dpi"] = 130

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "images")
os.makedirs(OUT, exist_ok=True)

C_MAIN = "#1f4e79"
C_MAIN_L = "#dce9f7"
C_ACCENT = "#c55a11"
C_ACCENT_L = "#fbe5d6"
C_GREEN = "#2e7d32"
C_GREEN_L = "#e3f2e0"
C_PURPLE = "#6a1b9a"
C_PURPLE_L = "#f0e4f7"
C_RED = "#c0392b"
C_RED_L = "#fdecea"
C_GRAY = "#5a5a5a"
C_GRAY_L = "#f0f0f0"
C_BORDER = "#2c3e50"
C_TEAL = "#00695c"
C_TEAL_L = "#e0f2f1"


def box(ax, x, y, w, h, text, fc, ec, fs=10, bold=False, tc="#1a1a1a", radius=0.012, lw=1.4):
    p = FancyBboxPatch((x, y), w, h,
                       boxstyle=f"round,pad=0,rounding_size={radius}",
                       linewidth=lw, edgecolor=ec, facecolor=fc, zorder=2)
    ax.add_patch(p)
    ax.text(x + w / 2, y + h / 2, text, ha="center", va="center",
            fontsize=fs, color=tc, zorder=3,
            fontweight="bold" if bold else "normal", linespacing=1.5)
    return x + w / 2, y + h / 2


def arrow(ax, p1, p2, label="", color=C_BORDER, style="-|>", lw=1.6, rad=0.0,
          fs=8.5, lcolor=None, ls="-", zorder=1):
    ax.add_patch(FancyArrowPatch(p1, p2, arrowstyle=style, mutation_scale=13,
                                 linewidth=lw, color=color, zorder=zorder,
                                 linestyle=ls, connectionstyle=f"arc3,rad={rad}"))
    if label:
        mx, my = (p1[0] + p2[0]) / 2, (p1[1] + p2[1]) / 2
        if abs(p2[0] - p1[0]) > abs(p2[1] - p1[1]):
            my += 0.026
        else:
            mx += 0.028
        ax.text(mx, my, label, ha="center", va="center", fontsize=fs,
                color=lcolor or color, zorder=4,
                bbox=dict(boxstyle="round,pad=0.22", fc="white", ec="none", alpha=0.93))


def new_ax(w=12, h=7):
    fig, ax = plt.subplots(figsize=(w, h))
    ax.set_xlim(0, 1)
    ax.set_ylim(0, 1)
    ax.axis("off")
    return fig, ax


def save(fig, name):
    path = os.path.join(OUT, name)
    fig.savefig(path, bbox_inches="tight", facecolor="white", pad_inches=0.28)
    plt.close(fig)
    print("saved:", name)


# ============================================================
# 图 1：@FeignClient 代理生成原理
# ============================================================
def fig1():
    fig, ax = new_ax(12.5, 8.4)
    ax.text(0.5, 0.975, "@FeignClient 代理对象是如何生成的",
            ha="center", va="center", fontsize=15, fontweight="bold", color=C_MAIN)

    # 左侧：启动期
    ax.add_patch(FancyBboxPatch((0.02, 0.06), 0.46, 0.86,
                                boxstyle="round,pad=0.008,rounding_size=0.012",
                                linewidth=1.6, edgecolor=C_MAIN, facecolor="#f8fbfe", zorder=1))
    ax.text(0.25, 0.905, "启动期（容器启动时一次性完成）", ha="center", va="center",
            fontsize=10.5, fontweight="bold", color=C_MAIN)

    steps = [
        ("① @EnableFeignClients\n注册 FeignClientsRegistrar", C_MAIN_L, C_MAIN),
        ("② 扫描指定包下的\n所有 @FeignClient 接口", C_MAIN_L, C_MAIN),
        ("③ 为每个接口创建\nFeignClientFactoryBean", C_MAIN_L, C_MAIN),
        ("④ 为每个客户端创建\n独立子上下文 FeignContext", C_ACCENT_L, C_ACCENT),
        ("⑤ Feign.Builder 组装\nContract / Encoder / Decoder\nClient / Retryer / Interceptor", C_ACCENT_L, C_ACCENT),
        ("⑥ ReflectiveFeign 生成\n动态代理对象并注册为 Bean", C_GREEN_L, C_GREEN),
    ]
    y = 0.780
    for text, fc, ec in steps:
        box(ax, 0.05, y, 0.40, 0.098, text, fc, ec, fs=8.6)
        y -= 0.122
        if y > 0.09:
            arrow(ax, (0.25, y + 0.024), (0.25, y), "", lw=1.4)

    # 右侧：运行期
    ax.add_patch(FancyBboxPatch((0.52, 0.06), 0.46, 0.86,
                                boxstyle="round,pad=0.008,rounding_size=0.012",
                                linewidth=1.6, edgecolor=C_GREEN, facecolor="#f7fdf8", zorder=1))
    ax.text(0.75, 0.905, "运行期（每次方法调用）", ha="center", va="center",
            fontsize=10.5, fontweight="bold", color=C_GREEN)

    rsteps = [
        ("① 业务代码调用接口方法\nfeignClient.getUserById(1001L)", C_GREEN_L, C_GREEN),
        ("② 代理拦截 → ReflectiveFeign\n.FeignInvocationHandler.invoke()", C_GREEN_L, C_GREEN),
        ("③ MethodMetadata 查表\n取出已解析好的 HTTP 方法/路径", C_GREEN_L, C_GREEN),
        ("④ RequestInterceptor 依次执行\n注入请求头等", C_TEAL_L, C_TEAL),
        ("⑤ Encoder 序列化请求体\nClient 发起 HTTP 请求", C_TEAL_L, C_TEAL),
        ("⑥ Decoder 反序列化响应\n→ 返回业务对象", C_TEAL_L, C_TEAL),
    ]
    y = 0.780
    for text, fc, ec in rsteps:
        box(ax, 0.55, y, 0.40, 0.098, text, fc, ec, fs=8.6)
        y -= 0.122
        if y > 0.09:
            arrow(ax, (0.75, y + 0.024), (0.75, y), "", lw=1.4)

    # 中间关联
    arrow(ax, (0.455, 0.44), (0.545, 0.44), "同一个代理对象", color=C_PURPLE, fs=8.4, rad=0)

    ax.text(0.5, 0.028,
            "★ 关键：接口方法上没有实现体，Spring 在启动时用 JDK 动态代理生成一个实现该接口的代理对象",
            ha="center", va="center", fontsize=9.4, color=C_ACCENT, style="italic")

    save(fig, "01-proxy-generation.png")


# ============================================================
# 图 2：一次调用的完整时序
# ============================================================
def fig2():
    fig, ax = new_ax(12.4, 8.6)
    ax.text(0.5, 0.980, "一次 Feign 调用的完整链路（OpenFeign 4.1.5 实测）",
            ha="center", va="center", fontsize=15, fontweight="bold", color=C_MAIN)

    # ===== 左：六步流程 =====
    ax.add_patch(FancyBboxPatch((0.02, 0.10), 0.52, 0.845,
                                boxstyle="round,pad=0.008,rounding_size=0.012",
                                linewidth=1.5, edgecolor=C_MAIN, facecolor="#f8fbfe", zorder=1))
    ax.text(0.28, 0.915, "Feign 客户端内部的六个步骤", ha="center", va="center",
            fontsize=10.5, fontweight="bold", color=C_MAIN)

    steps = [
        ("① 解析接口方法", "从 MethodMetadata 取出\n已解析好的 HTTP 方法与路径", C_MAIN_L, C_MAIN),
        ("② 执行拦截器", "RequestInterceptor 依次执行\n注入 X-Trace-Id 等请求头", C_TEAL_L, C_TEAL),
        ("③ 编码请求体", "Encoder 序列化（POST 时）\n组装 RequestTemplate", C_MAIN_L, C_MAIN),
        ("④ 发起 HTTP 请求", "Client 发送请求\n（默认 JDK HttpURLConnection）", C_MAIN_L, C_MAIN),
        ("⑤ 处理错误状态", "ErrorDecoder 判断状态码\n非 2xx 则抛 FeignException", C_RED_L, C_RED),
        ("⑥ 解码响应", "Decoder 反序列化响应体\n→ 返回业务对象", C_GREEN_L, C_GREEN),
    ]
    y = 0.805
    for name, desc, fc, ec in steps:
        box(ax, 0.045, y, 0.47, 0.095, name + "\n" + desc, fc, ec, fs=8.4)
        y -= 0.113
        if y > 0.135:
            arrow(ax, (0.28, y + 0.018), (0.28, y), "", lw=1.4)

    # ===== 右侧：三条泳道 =====
    ax.add_patch(FancyBboxPatch((0.565, 0.10), 0.415, 0.845,
                                boxstyle="round,pad=0.008,rounding_size=0.012",
                                linewidth=1.5, edgecolor=C_GRAY, facecolor="#fbfbfb", zorder=1))
    ax.text(0.7725, 0.915, "参与的三方", ha="center", va="center",
            fontsize=10.5, fontweight="bold", color=C_GRAY)

    # 泳道
    lanes = [
        (0.79, "调用方业务代码", C_MAIN),
        (0.60, "Feign 客户端（代理内部）", C_ACCENT),
        (0.41, "下游服务", C_GREEN),
    ]
    for y, name, ec in lanes:
        box(ax, 0.60, y - 0.055, 0.345, 0.075, name, "#ffffff", ec, fs=9.0, bold=True)

    # 交互箭头
    arrow(ax, (0.585, 0.79), (0.585, 0.60), "调用接口方法", color=C_MAIN, lw=1.8, fs=8.4, rad=0.0)
    arrow(ax, (0.578, 0.60), (0.578, 0.41), "", color=C_ACCENT, lw=1.8)
    arrow(ax, (0.545, 0.41), (0.545, 0.60), "", color=C_GREEN, lw=1.8, rad=0.0)
    ax.text(0.556, 0.505, "HTTP 请求", ha="left", va="center", fontsize=8.0,
            color=C_ACCENT, bbox=dict(boxstyle="round,pad=0.2", fc="white", ec="none", alpha=0.95))
    ax.text(0.556, 0.545, "HTTP 响应", ha="left", va="center", fontsize=8.0,
            color=C_GREEN, bbox=dict(boxstyle="round,pad=0.2", fc="white", ec="none", alpha=0.95))
    arrow(ax, (0.585, 0.60), (0.585, 0.79), "返回结果", color=C_MAIN, lw=1.8, fs=8.4, rad=0.28)

    # ===== 右下：实测日志 =====
    ax.add_patch(FancyBboxPatch((0.60, 0.115), 0.345, 0.250,
                                boxstyle="round,pad=0.006,rounding_size=0.01",
                                linewidth=1.3, edgecolor=C_GRAY, facecolor="#ffffff", zorder=1))
    ax.text(0.7725, 0.340, "实测日志（Logger.Level.FULL）", ha="center", va="center",
            fontsize=8.6, fontweight="bold", color=C_GRAY)
    ax.text(0.618, 0.305,
            "[拦截器] 已注入请求头:\n"
            "  method=GET, url=/api/users/1001,\n"
            "  X-Trace-Id=d306dedca1ee422...\n"
            "\n"
            "[UserFeignClient#getUserById]\n"
            "  ---> GET http://127.0.0.1:19001/\n"
            "       api/users/1001 HTTP/1.1\n"
            "\n"
            "[UserFeignClient#getUserById]\n"
            "  <--- HTTP/1.1 200 (49ms)",
            ha="left", va="top", fontsize=6.6, color="#333333", linespacing=1.35)

    ax.text(0.5, 0.045,
            "★ 关键：接口方法上没有实现体，Spring 在启动时用 JDK 动态代理生成代理对象；"
            "运行时由 ReflectiveFeign 的 InvocationHandler 拦截调用",
            ha="center", va="center", fontsize=9.2, color=C_ACCENT, style="italic")

    save(fig, "02-call-sequence.png")


# ============================================================
# 图 3：Contract 与 MethodMetadata
# ============================================================
def fig3():
    fig, ax = new_ax(12.2, 8.2)
    ax.text(0.5, 0.978, "Contract 契约解析：注解如何变成 MethodMetadata",
            ha="center", va="center", fontsize=15, fontweight="bold", color=C_MAIN)

    # ===== 左：接口声明 =====
    ax.add_patch(FancyBboxPatch((0.02, 0.32), 0.44, 0.61,
                                boxstyle="round,pad=0.008,rounding_size=0.012",
                                linewidth=1.5, edgecolor=C_MAIN, facecolor="#f8fbfe", zorder=1))
    ax.text(0.24, 0.895, "① 开发者声明的接口", ha="center", va="center",
            fontsize=10, fontweight="bold", color=C_MAIN)
    ax.text(0.042, 0.855,
            '@FeignClient(name = "feign-server",\n'
            '             url = "${...}")\n'
            'public interface UserFeignClient {\n'
            '\n'
            '    @GetMapping("/api/users/{id}")\n'
            '    UserDTO getUserById(\n'
            '            @PathVariable("id") Long id);\n'
            '\n'
            '    @GetMapping("/api/users")\n'
            '    List<UserDTO> listByDepartment(\n'
            '            @RequestParam(value="department",\n'
            '                        required=false)\n'
            '            String department);\n'
            '}',
            ha="left", va="top", fontsize=7.2, color="#1a1a1a", linespacing=1.5)

    # ===== 中：Contract 解析 =====
    ax.add_patch(FancyBboxPatch((0.485, 0.32), 0.215, 0.61,
                                boxstyle="round,pad=0.008,rounding_size=0.012",
                                linewidth=1.5, edgecolor=C_ACCENT, facecolor=C_ACCENT_L, zorder=1))
    ax.text(0.5925, 0.895, "② Contract 解析", ha="center", va="center",
            fontsize=10, fontweight="bold", color=C_ACCENT)
    ax.text(0.5925, 0.845,
            "SpringMvcContract\n（默认）\n\n"
            "或者\n\n"
            "Contract.Default\n（原生 Feign\n  @RequestLine）",
            ha="center", va="top", fontsize=8.0, color="#1a1a1a", linespacing=1.5)
    ax.text(0.5925, 0.475, "解析结果缓存\n在 MethodMetadata 中",
            ha="center", va="top", fontsize=8.2, color=C_ACCENT, fontweight="bold",
            linespacing=1.5)

    # ===== 右：MethodMetadata =====
    ax.add_patch(FancyBboxPatch((0.725, 0.32), 0.255, 0.61,
                                boxstyle="round,pad=0.008,rounding_size=0.012",
                                linewidth=1.5, edgecolor=C_GREEN, facecolor=C_GREEN_L, zorder=1))
    ax.text(0.8525, 0.895, "③ MethodMetadata", ha="center", va="center",
            fontsize=10, fontweight="bold", color=C_GREEN)
    ax.text(0.742, 0.845,
            "configKey()\n"
            "  → UserFeignClient#getUserById(Long)\n"
            "\n"
            "method()\n"
            "  → GET\n"
            "\n"
            "url()\n"
            "  → /api/users/{id}\n"
            "\n"
            "template()\n"
            "  → 解析后的 RequestTemplate",
            ha="left", va="top", fontsize=7.2, color="#1a1a1a", linespacing=1.5)

    arrow(ax, (0.462, 0.62), (0.483, 0.62), "", lw=1.8)
    arrow(ax, (0.702, 0.62), (0.723, 0.62), "", lw=1.8)

    # ===== 底部：参数处理方式 =====
    ax.add_patch(FancyBboxPatch((0.02, 0.035), 0.96, 0.255,
                                boxstyle="round,pad=0.006,rounding_size=0.012",
                                linewidth=1.4, edgecolor=C_GRAY, facecolor="#fbfbfb", zorder=1))
    ax.text(0.045, 0.262, "参数处理方式对照（SpringMvcContract）", fontsize=10,
            fontweight="bold", color=C_MAIN)
    ax.text(0.045, 0.125,
            "@PathVariable(\"id\")      → 替换 URL 路径中的 {id} 占位符\n"
            "@RequestParam(\"name\")    → 追加到查询字符串 ?name=xxx\n"
            "@RequestHeader(\"h\")       → 作为 HTTP 请求头\n"
            "@RequestBody               → 由 Encoder 序列化为请求体\n"
            "@QueryMap                  → 把 Map 的每个 key 展开为查询参数\n"
            "无注解的简单类型           → 默认按 @RequestParam 处理",
            ha="left", va="center", fontsize=8.4, color="#333333", linespacing=1.75)

    save(fig, "03-contract-metadata.png")


# ============================================================
# 图 4：编解码器与错误处理体系
# ============================================================
def fig4():
    fig, ax = new_ax(12, 7.4)
    ax.text(0.5, 0.972, "Feign 的编解码与错误处理体系",
            ha="center", va="center", fontsize=15, fontweight="bold", color=C_MAIN)

    # 请求侧
    ax.add_patch(FancyBboxPatch((0.025, 0.52), 0.46, 0.40,
                                boxstyle="round,pad=0.008,rounding_size=0.012",
                                linewidth=1.5, edgecolor=C_MAIN, facecolor="#f8fbfe", zorder=1))
    ax.text(0.255, 0.885, "请求侧：Encoder 编码器", ha="center", va="center",
            fontsize=10.5, fontweight="bold", color=C_MAIN)
    box(ax, 0.05, 0.715, 0.41, 0.095, "SpringEncoder（默认）\n借助 HttpMessageConverter 做 JSON 序列化",
        C_MAIN_L, C_MAIN, fs=8.4)
    box(ax, 0.05, 0.575, 0.41, 0.095, "自定义编码器（包装默认实现）\n加签 / 加密 / 埋点",
        "#fff2cc", "#bf9000", fs=8.4)
    ax.text(0.255, 0.535, "★ 自定义编码器应采用「委托模式」，否则会丢掉 HttpMessageConverter 能力",
            ha="center", va="center", fontsize=7.6, color=C_RED, style="italic")

    # 响应侧
    ax.add_patch(FancyBboxPatch((0.515, 0.52), 0.46, 0.40,
                                boxstyle="round,pad=0.008,rounding_size=0.012",
                                linewidth=1.5, edgecolor=C_GREEN, facecolor="#f7fdf8", zorder=1))
    ax.text(0.745, 0.885, "响应侧：Decoder 解码器 + ErrorDecoder", ha="center", va="center",
            fontsize=10.5, fontweight="bold", color=C_GREEN)
    box(ax, 0.54, 0.715, 0.41, 0.095, "SpringDecoder（默认）\n2xx 时反序列化响应体",
        C_GREEN_L, C_GREEN, fs=8.4)
    box(ax, 0.54, 0.575, 0.41, 0.095, "ErrorDecoder（默认 / 自定义）\n非 2xx 时抛 FeignException",
        C_RED_L, C_RED, fs=8.4)
    ax.text(0.745, 0.535, "★ Response.Body 只能读一次，ErrorDecoder 里读完就没了",
            ha="center", va="center", fontsize=7.6, color=C_RED, style="italic")

    # 底部：异常体系
    ax.add_patch(FancyBboxPatch((0.025, 0.035), 0.95, 0.455,
                                boxstyle="round,pad=0.006,rounding_size=0.012",
                                linewidth=1.4, edgecolor=C_GRAY, facecolor="#fbfbfb", zorder=1))
    ax.text(0.05, 0.46, "调用失败时抛出的异常（Feign 13.5 实测的类名）", fontsize=10,
            fontweight="bold", color=C_MAIN)

    exc = [
        ("RetryableException", "连接失败 / 读取超时\n（IOException 的子类）", C_ACCENT_L, C_ACCENT, 0.05),
        ("FeignException\n├ $BadRequest (400)\n├ $Unauthorized (401)\n├ $Forbidden (403)\n├ $NotFound (404)\n├ $InternalServerError (500)", "HTTP 4xx / 5xx\n状态码异常", C_RED_L, C_RED, 0.285),
        ("DecodeException", "响应体反序列化失败", C_PURPLE_L, C_PURPLE, 0.60),
        ("NoFallbackAvailableException", "开启熔断器但未配置\nfallback / fallbackFactory", "#fff2cc", "#bf9000", 0.80),
    ]
    for name, desc, fc, ec, x in exc:
        box(ax, x, 0.075, 0.185, 0.325, name + "\n\n" + desc, fc, ec, fs=7.6)

    ax.text(0.05, 0.055,
            "★ 观测到的真实现象：500 → FeignException$InternalServerError；404 → 自定义 ResourceNotFoundException；"
            "读超时 → TimeoutException（被熔断器 TimeLimiter 捕获）",
            ha="left", va="center", fontsize=7.8, color="#333333")

    save(fig, "04-codec-error.png")


# ============================================================
# 图 5：容错机制（超时/重试/熔断降级）
# ============================================================
def fig5():
    fig, ax = new_ax(12.4, 9.0)
    ax.text(0.5, 0.980, "OpenFeign 的三层容错机制",
            ha="center", va="center", fontsize=15, fontweight="bold", color=C_MAIN)

    # ===== 第 1 层：超时 =====
    box(ax, 0.02, 0.640, 0.30, 0.270, "", C_MAIN_L, C_MAIN)
    ax.text(0.17, 0.875, "第 1 层：超时控制", ha="center", va="center",
            fontsize=10.2, fontweight="bold", color=C_MAIN)
    ax.text(0.035, 0.845, "connectTimeout  建连超时\nreadTimeout     读取响应超时\n\n"
                         "单位是【毫秒】，不是秒！\n\n实测：readTimeout=5s，服务端 sleep 8s\n"
                         "  → Read timed out，elapsedMs=6008",
            ha="left", va="top", fontsize=7.9, color="#1a1a1a", linespacing=1.62)

    # ===== 第 2 层：重试 =====
    box(ax, 0.35, 0.640, 0.30, 0.270, "", C_ACCENT_L, C_ACCENT)
    ax.text(0.50, 0.875, "第 2 层：重试 Retryer", ha="center", va="center",
            fontsize=10.2, fontweight="bold", color=C_ACCENT)
    ax.text(0.365, 0.845, "Retryer.Default()      默认重试 5 次\nRetryer.NEVER_RETRY   不重试（安全默认）\n\n"
                         "★ 只对 IOException（连接失败）重试\n★ POST 非幂等，重试会重复下单！\n\n"
                         "Spring Cloud 默认已是 NEVER_RETRY，\n自己定义 Retryer Bean 会覆盖它",
            ha="left", va="top", fontsize=7.9, color="#1a1a1a", linespacing=1.58)

    # ===== 第 3 层：熔断降级 =====
    box(ax, 0.68, 0.640, 0.30, 0.270, "", C_GREEN_L, C_GREEN)
    ax.text(0.83, 0.875, "第 3 层：熔断降级", ha="center", va="center",
            fontsize=10.2, fontweight="bold", color=C_GREEN)
    ax.text(0.695, 0.845, "需要三个条件同时满足：\n"
                         "① 引入 starter-circuitbreaker-resilience4j\n"
                         "② spring.cloud.openfeign.circuitbreaker.enabled=true\n"
                         "③ @FeignClient 配置 fallback / fallbackFactory",
            ha="left", va="top", fontsize=7.9, color="#1a1a1a", linespacing=1.66)

    # ===== 熔断器状态机 =====
    ax.text(0.83, 0.605, "熔断器状态机（实测）", ha="center", va="center",
            fontsize=9.8, fontweight="bold", color=C_GREEN)

    sx = [0.695, 0.795, 0.895]
    snames = ["CLOSED", "OPEN", "HALF_OPEN"]
    sdesc = ["正常放行\n统计失败率", "直接拒绝\n不再打下游", "放行少量\n试探恢复"]
    for i, (x, n, d) in enumerate(zip(sx, snames, sdesc)):
        fc = C_GREEN_L if n == "CLOSED" else (C_RED_L if n == "OPEN" else "#fff2cc")
        ec = C_GREEN if n == "CLOSED" else (C_RED if n == "OPEN" else "#bf9000")
        box(ax, x, 0.445, 0.095, 0.125, n + "\n" + d, fc, ec, fs=7.2)

    ax.text(0.83, 0.415, "失败率 ≥ 50% 且调用数 ≥ 3 → OPEN\n"
                        "OPEN 后请求被直接拒绝（notPermitted 递增）",
            ha="center", va="top", fontsize=7.5, color="#333333", linespacing=1.6)

    # ===== 实测数据 =====
    ax.add_patch(FancyBboxPatch((0.68, 0.035), 0.30, 0.305,
                                boxstyle="round,pad=0.006,rounding_size=0.012",
                                linewidth=1.4, edgecolor=C_GRAY, facecolor="#fbfbfb", zorder=1))
    ax.text(0.695, 0.315, "实测状态变化", fontsize=9, fontweight="bold", color=C_GRAY)
    ax.text(0.695, 0.272,
            "第 1 次   CLOSED   failed=1\n"
            "第 2 次   CLOSED   failed=2\n"
            "第 3 次   OPEN     failureRate=100%\n"
            "第 4 次   OPEN     notPermitted=1\n"
            "第 5 次   OPEN     notPermitted=2\n"
            "第 6 次   OPEN     notPermitted=3",
            ha="left", va="top", fontsize=7.5, color="#1a1a1a", linespacing=1.7)

    # ===== 底部：两套配置体系 =====
    ax.add_patch(FancyBboxPatch((0.02, 0.035), 0.63, 0.305,
                                boxstyle="round,pad=0.006,rounding_size=0.012",
                                linewidth=1.5, edgecolor=C_RED, facecolor="#fffaf8", zorder=1))
    ax.text(0.04, 0.315, "★ 熔断器配置的两套体系（最隐蔽的坑）",
            fontsize=10, fontweight="bold", color=C_RED)
    ax.text(0.04, 0.268,
            "spring.cloud.circuitbreaker.resilience4j.configs.default    写这里【不生效】\n"
            "resilience4j.circuitbreaker.configs.default                  写这里才生效",
            ha="left", va="top", fontsize=7.9, color="#1a1a1a", linespacing=1.7)
    ax.text(0.04, 0.145,
            "实测：写在前者，运行时读到的仍是 Resilience4j 默认值（slidingWindowSize=100、\n"
            "minimumNumberOfCalls=100），熔断器永远打不开、状态一直是 CLOSED；\n"
            "改到后者后，第 3 次调用即 OPEN，notPermitted 开始递增。",
            ha="left", va="top", fontsize=7.9, color="#333333", linespacing=1.65)

    save(fig, "05-fault-tolerance.png")


# ============================================================
# 图 6：扩展点与配置全景
# ============================================================
def fig6():
    fig, ax = new_ax(12.4, 8.6)
    ax.text(0.5, 0.980, "OpenFeign 扩展点与配置全景",
            ha="center", va="center", fontsize=15, fontweight="bold", color=C_MAIN)

    # ===== 左：扩展点 =====
    ax.add_patch(FancyBboxPatch((0.02, 0.315), 0.47, 0.635,
                                boxstyle="round,pad=0.008,rounding_size=0.012",
                                linewidth=1.5, edgecolor=C_MAIN, facecolor="#f8fbfe", zorder=1))
    ax.text(0.255, 0.915, "扩展点（按生效作用域分组）", ha="center", va="center",
            fontsize=10.5, fontweight="bold", color=C_MAIN)

    ax.text(0.045, 0.865, "【全局】对所有 Feign 客户端生效", fontsize=9.2,
            fontweight="bold", color=C_ACCENT)
    ax.text(0.045, 0.810,
            "RequestInterceptor   注入公共请求头\n"
            "Contract             决定如何解析注解\n"
            "Encoder / Decoder    编解码器\n"
            "ErrorDecoder         错误状态码处理\n"
            "Retryer              重试策略\n"
            "Request.Options      超时配置\n"
            "Feign.Builder        Client（HTTP 客户端）",
            ha="left", va="top", fontsize=8.0, color="#1a1a1a", linespacing=1.62)

    ax.text(0.045, 0.560, "【客户端专属】@FeignClient(configuration=...)", fontsize=9.2,
            fontweight="bold", color=C_TEAL)
    ax.text(0.045, 0.512,
            "只对指定客户端生效\n"
            "\n"
            "★ 该配置类不能加 @Configuration 注解，\n"
            "  否则会被组件扫描到变成全局配置！\n"
            "\n"
            "★ 想包装默认 Encoder，正确做法是\n"
            "  FeignBuilderCustomizer（见工程示例）",
            ha="left", va="top", fontsize=8.0, color="#1a1a1a", linespacing=1.62)

    # ===== 右：配置项 =====
    ax.add_patch(FancyBboxPatch((0.51, 0.315), 0.47, 0.635,
                                boxstyle="round,pad=0.008,rounding_size=0.012",
                                linewidth=1.5, edgecolor=C_GREEN, facecolor="#f7fdf8", zorder=1))
    ax.text(0.745, 0.915, "核心配置项", ha="center", va="center",
            fontsize=10.5, fontweight="bold", color=C_GREEN)

    cfgs = [
        ("spring.cloud.openfeign.enabled", "true", "客户端总开关", C_GREEN),
        ("spring.cloud.openfeign.contract", "springmvc", "契约类型", C_GREEN),
        ("spring.cloud.openfeign.client.config.default\n  .connectTimeout / .readTimeout", "3000 / 6000", "超时（毫秒）", C_GREEN),
        ("spring.cloud.openfeign.client.config.default\n  .loggerLevel", "FULL", "日志级别", C_GREEN),
        ("spring.cloud.openfeign.circuitbreaker.enabled", "true", "★ 熔断开关（默认 false）", "#bf9000"),
        ("resilience4j.circuitbreaker.configs.default\n  .slidingWindowSize", "5", "滑动窗口大小", "#bf9000"),
        ("resilience4j.circuitbreaker.configs.default\n  .minimumNumberOfCalls", "3", "最小调用次数", "#bf9000"),
        ("resilience4j.circuitbreaker.configs.default\n  .failureRateThreshold", "50", "失败率阈值(%)", "#bf9000"),
    ]
    y = 0.865
    for key, val, desc, ec in cfgs:
        ax.text(0.53, y, key, ha="left", va="top", fontsize=7.4,
                color="#1a1a1a", linespacing=1.4)
        ax.text(0.965, y, val, ha="right", va="top", fontsize=7.6,
                color=ec, fontweight="bold")
        y -= 0.068

    # ===== 底部 =====
    ax.add_patch(FancyBboxPatch((0.02, 0.035), 0.96, 0.245,
                                boxstyle="round,pad=0.006,rounding_size=0.012",
                                linewidth=1.4, edgecolor=C_GRAY, facecolor="#fbfbfb", zorder=1))
    ax.text(0.045, 0.253, "@FeignClient 属性速查", fontsize=9.8,
            fontweight="bold", color=C_MAIN)
    ax.text(0.045, 0.145,
            "name           服务名；用 name= 时走 LoadBalancer 负载均衡     url            固定地址；与 name 互斥\n"
            "path           所有方法路径的前缀                               configuration  客户端专属配置类\n"
            "fallback       降级类（实现原接口，拿不到异常）                 fallbackFactory 降级工厂（★ 能拿到异常）\n"
            "decode404      404 是否走 ErrorDecoder（默认 true）             contextId      上下文隔离标识",
            ha="left", va="center", fontsize=7.8, color="#333333", linespacing=1.8)

    save(fig, "06-extension-config.png")


if __name__ == "__main__":
    fig1()
    fig2()
    fig3()
    fig4()
    fig5()
    fig6()
    print("ALL DONE")
