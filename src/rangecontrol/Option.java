package rangecontrol;

enum Option {
    POWER("允许工作","关机时按 GT 控制器原有逻辑处理进行中的配方"),
    BATCH("批处理","允许一次处理多批配方"),
    SPLIT("输入分离","各输入总线独立匹配配方"),
    LOCK("配方锁定","解除锁定会清除已记住的配方"),
    VOID("溢出处理","允许销毁时可能永久损失产物","全保护","弃物品","弃流体","全丢弃"),
    MUTE("消音","切换控制器消音"),
    MODE("工作模式","各自切换到下一模式，已变化的机器跳过","下一档"),
    PARALLEL("并行上限","0 表示始终最大，超过设备上限会跳过"),
    CHECK("检查结构","仅在 GT 的检查冷却结束后执行","检查"),
    SIDES("ME 全面连接","关闭后仅正面连接，可能改变网络拓扑"),
    AUTO("自动拉取","切换时 GT 会重建或清空过滤列表"),
    ITEM_MIN("物品阈值","自动拉取的最少物品数"),
    FLUID_MIN("流体阈值","自动拉取的最少流体量，单位 mB"),
    INTERVAL("刷新周期","自动拉取间隔，单位 tick"),
    FAST("加速配方检查","ME 输入变化时加速检查"),
    OPTIMIZE("样板优化","ME 合成输入总线的样板优化"),
    FILTER("过滤模板","覆盖同类手动输入的 16 个过滤槽，含空槽","覆盖"),
    CIRCUIT("电路模板","覆盖 ME 物品输入总线的虚拟电路，含空槽","覆盖"),
    CELL("输出锁定","由存储元件决定，只读");

    static final Option[] ALL=values();
    final String name, help;
    final String[] choices;
    Option(String name,String help,String... choices) {
        this.name=name;
        this.help=help;
        this.choices=choices.length==0 ? new String[]{"关","开"} : choices;
    }
    boolean number() { return this==PARALLEL || this==ITEM_MIN || this==FLUID_MIN || this==INTERVAL; }
    boolean template() { return this==FILTER || this==CIRCUIT; }
    String format(int n) {
        if (n<0) return "保持";
        if (this==PARALLEL && n==0) return "最大";
        if (number()) return Integer.toString(n);
        return choices[n];
    }
    boolean accepts(int n) {
        if (n==-1) return true;
        if (number()) return n>0 || (this==PARALLEL && n==0);
        return this!=CELL && n>=0 && n<choices.length;
    }
}
