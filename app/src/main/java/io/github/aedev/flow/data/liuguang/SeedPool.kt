package io.github.aedev.flow.data.liuguang

enum class PoolLanguage { ZH, EN }

enum class PoolCategory { TECH, FINANCE, HUMANITIES }

enum class PoolTier { FORMAL, OBSERVE }

data class SeedChannel(
    val id: String,
    val displayName: String,
    val handle: String?,
    val channelId: String? = null,
    val language: PoolLanguage,
    val category: PoolCategory,
    val tier: PoolTier = PoolTier.FORMAL,
    val lowFrequencyExempt: Boolean = false,
) {
    val identityVerified: Boolean get() = handle != null || channelId != null
}

/** 流光预制池 v0.2：中文14/英文16正式，观察3。中文8个待核身份已于 2027-01-01 核实补齐，正式池全进供给。 */
object SeedPool {
    val channels: List<SeedChannel> =
        listOf(
            SeedChannel("zh-hungyi-lee", "李宏毅 Hung-yi Lee", "@HungyiLeeNTU", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-laoshi-tanxin", "老石谈芯", null, channelId = "UC5mVFJf71Ax6TJZcbmTnilw", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-linyi", "林亦LYi", "@lyi", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-geekerwan", "极客湾 Geekerwan", "@geekerwan1024", channelId = "UCeUJO1H3TEXu2syfAAPjYKQ", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-tech-shrimp", "技术爬爬虾", "@tech-shrimp", channelId = "UCa6D2k5qhpOI9I-WT8fpd6g", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-chaiknows", "柴知道", "@chaiknowsofficialchannel982", channelId = "UCQtwvRQWnT5Buh9hpvNNryQ", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-xiaolin", "小Lin说", "@xiao_lin_shuo", channelId = "UCilwQlk62k1z7aUEZPOB6yw", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-dannydata", "小丹尼 DannyData", "@dannydata", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-iclab", "IC实验室", "@iclab", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-mindi", "敏迪選讀", null, channelId = "UCH6GnFl2Lk2sxDGdV7GuJzA", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-xiaoyuehan", "小约翰可汗", null, channelId = "UCAeIZxbLS06qOpBTAGT1qxA", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-shipindao", "食贫道", "@shipindao", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-li-tianhao", "李天豪", "@leecehao", channelId = "UCOrcp--cu4Egwdc07X44btA", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-fan-qi-fei", "范琪斐的美國時間", "@fanamericantime", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("en-asianometry", "Asianometry", "@Asianometry", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-sebastian-lague", "Sebastian Lague", "@SebastianLague", language = PoolLanguage.EN, category = PoolCategory.TECH, lowFrequencyExempt = true),
            SeedChannel("en-welch-labs", "Welch Labs", "@WelchLabsVideo", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-ai-explained", "AI Explained", "@aiexplained-official", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-jeff-geerling", "Jeff Geerling", "@JeffGeerling", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-stuff-made-here", "Stuff Made Here", "@StuffMadeHere", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-practical-engineering", "Practical Engineering", "@PracticalEngineeringChannel", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-branch-education", "Branch Education", "@BranchEducation", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-ben-eater", "Ben Eater", "@BenEater", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-money-macro", "Money & Macro", "@MoneyMacro", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-patrick-boyle", "Patrick Boyle", "@PBoyle", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-plain-bagel", "The Plain Bagel", "@ThePlainBagel", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-pensioncraft", "PensionCraft", "@Pensioncraft", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-toldinstone", "toldinstone", "@toldinstone", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-tim-traveller", "The Tim Traveller", "@TheTimTraveller", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-stewart-hicks", "Stewart Hicks", "@StewartHicks", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("obs-ai-superdomain", "AI超元域", "@AIsuperdomain", language = PoolLanguage.ZH, category = PoolCategory.TECH, tier = PoolTier.OBSERVE),
            SeedChannel("obs-wizard-finance", "巫师财经", null, language = PoolLanguage.ZH, category = PoolCategory.FINANCE, tier = PoolTier.OBSERVE),
            SeedChannel("obs-neo", "neo", "@neoexplains", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES, tier = PoolTier.OBSERVE),
        )

    val formal: List<SeedChannel> get() = channels.filter { it.tier == PoolTier.FORMAL }

    /** 只有身份已核（handle 或 channelId）的正式池频道进供给。 */
    val supplyReady: List<SeedChannel> get() = formal.filter { it.identityVerified }
}
