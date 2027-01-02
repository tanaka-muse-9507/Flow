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

/**
 * 流光预制池 step12：正式152人（中文76/英文76，科技/财经/人文），观察4（含不良林）。
 * 中文新增12（扩容表8+X Lite摸底4）、英文新增10（扩容表）。
 * 王骁/差评君/漫士沉思录/汤质看本质 handle 待核：handle/channelId 留空，
 * [identityVerified] 门控使其不进 [supplyReady]，核实后补身份即自动进供给，不编造 handle。
 */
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
            SeedChannel("zh-wangxiao", "王骁Albert", null, language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-banfo", "半佛仙人", "@banfoxianren", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-bidao", "毕导THU", "@thu4878", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-chaiping", "差评君", null, language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-valley101", "硅谷101", "@thevalley101", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-manshi", "漫士沉思录", null, language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES, lowFrequencyExempt = true),
            SeedChannel("zh-tangzhi", "汤质看本质", null, language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES, lowFrequencyExempt = true),
            SeedChannel("zh-li-yongle", "李永乐老师官方", "@李永乐老师官方", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-next-token", "Next Token｜词元之外", null, channelId = "UC_9pr_usdNG29RauPFwIFQw", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-alchain", "Alchain花生（花叔）", "@Alchain", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-tinyfool", "Tinyfool的胡说八道", "@tinyfoolvoice", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES, lowFrequencyExempt = true),
            SeedChannel("zh-inficheesy", "無限芝士 InfiCheesy", "@InfiCheesy", channelId = "UCtWLGD1JkD-LEymBfLf5yKw", language = PoolLanguage.ZH, category = PoolCategory.TECH),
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
            SeedChannel("en-wendover", "Wendover Productions", "@wendoverproductions", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-city-beautiful", "City Beautiful", "@citybeautiful", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES, lowFrequencyExempt = true),
            SeedChannel("en-not-just-bikes", "Not Just Bikes", "@notjustbikes", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-history-matters", "History Matters", "@historymatters", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-map-men", "Jay Foreman / Map Men", "@jayandmark", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES, lowFrequencyExempt = true),
            SeedChannel("en-coldfusion", "ColdFusion", "@coldfusion", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-acquired", "Acquired", "@AcquiredFM", language = PoolLanguage.EN, category = PoolCategory.FINANCE, lowFrequencyExempt = true),
            SeedChannel("en-ben-felix", "Ben Felix", "@benfelixcsi", language = PoolLanguage.EN, category = PoolCategory.FINANCE, lowFrequencyExempt = true),
            SeedChannel("en-damodaran", "Aswath Damodaran", "@aswathdamodaranonvaluation", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-core-dumped", "Core Dumped", "@coredumpped", language = PoolLanguage.EN, category = PoolCategory.TECH),
            // step12 新增100人（逐人核 handle/channelId + 近90天长视频活跃，2027-01-02 核验）：
            SeedChannel("zh-mediastorm6801", "Mediastorm影视飓风", "@mediastorm6801", channelId = "UC2cRwTuSWxxEtrRnT4lrlQA", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-hetongxue", "HTX Studio", "@hetongxue", channelId = "UCP5Kd0smdWe9H_bDH-73c6Q", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-zhongwenze", "钟文泽", "@zhongwenze", channelId = "UCT1YrR_CLpwosODYagzhm7Q", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-fview-cn", "爱否科技", "@FView-CN", channelId = "UC6ISXkvMtP_Je1ITiYIJSSA", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-xbcp", "Xiaobai's Tech Reviews", "@XBCP", channelId = "UCAfjft9lL5fMFf6PEUfksPg", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-testvcn", "TESTV", "@testvcn", channelId = "UC9v3JGut2Z1PxrXEpGzgEAA", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-kjmx", "科技美学", "@KJMX", channelId = "UCAC204niCVvtDRDFYSiK7Cg", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-joeman", "Joeman", "@joeman", channelId = "UCPRWWKG0VkBA0Pqa4Jr5j0Q", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-kocpc", "電腦王阿達", "@kocpc", channelId = "UCcQA-MzQxCvET1S-BekQdAA", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-ahui3c", "3C 達人廖阿輝", "@ahui3c", channelId = "UCRYqahgE21gr3N-TPXjXhLQ", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-mu-li", "跟李沐学AI", "@mu_li", channelId = "UC8WCW6C3BWLKSZ5cMzD8Gyw", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-coder-yupi", "程序员鱼皮", "@coder_yupi", channelId = "UCpdhHoryE8hB6jb5hQROx4Q", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-qiuzhi2046", "秋芝2046", "@qiuzhi2046", channelId = "UCrC3GjeSkxXgJ2hLQ2D-m4w", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-yuanchuan", "饭统戴老板", "@yuanchuan", channelId = "UC_wHSRFs11H_obceG_457rw", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-meitoujun", "美投讲美股", "@MeiTouJun", channelId = "UCBUH38E0ngqvmTqdchWunwQ", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-zrbro", "柴鼠兄弟 ZRBros", "@ZRBro", channelId = "UC45i13dEfEVac2IEJT_Nr5Q", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-yutinghaofinance", "游庭皓的財經皓角", "@yutinghaofinance", channelId = "UC0lbAQVpenvfA2QqzsRtL_g", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-gooaye", "Gooaye 股癌", "@Gooaye", channelId = "UC23rnlQU_qE3cec9x709peA", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-upright-tw", "又上財經學院", "@upright-tw", channelId = "UC3GeULpLgXi1TNDAv0nyN5Q", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-buy", "不Buy教主陳重銘", "@不敗教主陳重銘", channelId = "UC5-P8Qf_gtieYiYN1kyyOSw", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-muddydirtywater", "渾水知識頻道", "@muddydirtywater", channelId = "UCdgBHGdr74w-E6rRd6luaeQ", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-", "龔成老師 致富平台", "@龔成老師致富平台", channelId = "UCYWrfIFckZ_su_G_XtF9LZA", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-shunchinglung", "孫慶龍之財報魔法師", "@ShunChingLung", channelId = "UCJthBchDkrwSJKeJGymEJ0Q", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-clplus", "冲浪普拉斯", "@clplus", channelId = "UCZNxe_9FQAK2Z3suwaZlwpQ", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-kuakuaxiang", "大象放映室", "@kuakuaxiang", channelId = "UCCbYWuRvD2q_3qSla1gNHtg", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-shenyifei", "Shen Yifei", "@ShenYiFei", channelId = "UCJOe_3bqa6yH8Kb0QlF30Bg", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-chuchushoetw", "啾啾鞋", "@chuchushoeTW", channelId = "UCIF_gt4BfsWyM_2GOcKXyEQ", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-rayduenglish", "阿滴", "@rayduenglish", channelId = "UCeo3JwE3HezUWFdVcehQk9Q", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-ndwtb", "脑洞乌托邦", "@NDWTB", channelId = "UC2tQpW0dPiyWPebwBSksJ_g", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-superycinema", "超級歪 SuperY", "@superycinema", channelId = "UCAM7yIYvZGYLJR6z6RqLlNw", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-ladyflavor", "好味小姐 Lady Flavor", "@LadyFlavor", channelId = "UCOz7W0VH--2WlqAE_3jtL4w", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-helloiamhook", "HOOK", "@helloiamhook", channelId = "UCbIJeyl_va8MG2xx0q4Uobg", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-dontkjoanne", "末羊子 dontkjoanne", "@dontkjoanne", channelId = "UC95fnKc0FYxhAiB3GQfzoZQ", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("en-mkbhd", "Marques Brownlee", "@mkbhd", channelId = "UCBJycsmduvYEL83R_U4JriQ", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-dave2d", "Dave2D", "@Dave2D", channelId = "UCVYamHliCI9rw1tHR1xbkfw", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-mrwhosetheboss", "Mrwhosetheboss", "@Mrwhosetheboss", channelId = "UCMiJRAwDNSNzuYeN2uWa0pA", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-gamersnexus", "Gamers Nexus", "@GamersNexus", channelId = "UChIs72whgZI9w6d6FhwGGHA", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-hardwareunboxed", "Hardware Unboxed", "@Hardwareunboxed", channelId = "UCI8iQa1hv7oV_Z8D35vVuSg", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-digitalfoundry", "Digital Foundry", "@DigitalFoundry", channelId = "UC9PBzalIcEQCsiIkq36PyUA", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-level1techs", "Level1Techs", "@Level1Techs", channelId = "UC4w1YQAJMWOz4qtxinq55LQ", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-servethehomevideo", "ServeTheHome", "@ServeTheHomeVideo", channelId = "UCv6J_jJa8GJqFwQNgNrMuww", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-explainingcomputers", "ExplainingComputers", "@ExplainingComputers", channelId = "UCbiGcwDWZjz05njNPrJU7jA", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-networkchuck", "NetworkChuck", "@NetworkChuck", channelId = "UC9x0AN7BWHpCDHSm9NiJFJQ", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-johnhammond", "John Hammond", "@_JohnHammond", channelId = "UCVeW9qkBjo3zosnqUbG7CFw", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-liveoverflow", "LiveOverflow", "@LiveOverflow", channelId = "UClcE-kVhqyiHCcjYwcpfj9w", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-3blue1brown", "3Blue1Brown", "@3blue1brown", channelId = "UCYO_jab_esuFRV4b17AJtAw", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-statquest", "StatQuest with Josh Starmer", "@statquest", channelId = "UCtYLUTtgS3k1Fg4y5tAhLbw", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-yannickilcher", "Yannic Kilcher", "@YannicKilcher", channelId = "UCZHmQk67mSJgfCCTn7xBfew", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-twominutepapers", "Two Minute Papers", "@TwoMinutePapers", channelId = "UCbfYPyITQ-7l4upoX8nvctg", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-veritasium", "Veritasium", "@veritasium", channelId = "UCHnyfMqiRRG1u-2MsSQLbXA", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-smartereveryday", "SmarterEveryDay", "@smartereveryday", channelId = "UC6107grRI4m0o2-emgoDnAA", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-technologyconnections", "Technology Connections", "@TechnologyConnections", channelId = "UCy0tKL1T7wFoYcxCe0xjN6Q", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-josephcarlsonshow", "Joseph Carlson", "@JosephCarlsonShow", channelId = "UCbta0n8i6Rljh0obO7HzG9A", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-everythingmoney", "Everything Money", "@EverythingMoney", channelId = "UChBVf9YnourrEDTsbbwJPRA", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-value-investing", "Value Investing with Sven Carlin, Ph.D.", "@Value-Investing", channelId = "UCrTTBSUr0zhPU56UQljag5A", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-learntoinvest", "Learn to Invest - Investors Grow", "@LearntoInvest", channelId = "UCSglJMvX-zSgv3PEJIE_inw", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-newmoneyyoutube", "New Money", "@NewMoneyYouTube", channelId = "UCvSXMi2LebwJEM1s4bz5IBA", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-rob-berger", "Rob Berger", "@rob_berger", channelId = "UC9C17-OMxa-7oRSaCtztObw", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-erintalksmoney", "Erin Talks Money ｜ Erin Moriarity", "@ErinTalksMoney", channelId = "UCpXipTyhIY9kprpvVd-lu0A", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-moneyguyshow", "The Money Guy Show", "@MoneyGuyShow", channelId = "UC9vUu4vlIlMC0dHQCTvQPbg", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-howmoneyworks", "How Money Works", "@HowMoneyWorks", channelId = "UCkCGANrihzExmu9QiqZpPlQ", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-companyman114", "Company Man", "@companyman114", channelId = "UCQMyhrt92_8XM0KgZH6VnRg", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-modernmba", "Modern MBA", "@ModernMBA", channelId = "UCbzVRTkX3bzNZuBd9In4XyA", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-wallstreetmillennial", "Wall Street Millennial", "@wallstreetmillennial", channelId = "UCUyH4QfXX-5NOT0bULqG6lQ", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-logicallyanswered", "Logically Answered", "@LogicallyAnswered", channelId = "UCZRoNJu1OszFqABP8AuJIuw", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-slidebean", "Slidebean", "@slidebean", channelId = "UC4bq21IPPbpu0Qrsl7LW0sw", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-cgpgrey", "CGP Grey", "@CGPGrey", channelId = "UC2C_jShtL725hvbm1arSV9w", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-halfasinteresting", "Half as Interesting", "@halfasinteresting", channelId = "UCuCkxoKLYO_EQ2GeFtbM_bw", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-reallifelore", "RealLifeLore", "@RealLifeLore", channelId = "UCP5tjEmvPItGyLhmjdwP7Ww", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-nerdwriter1", "Nerdwriter1", "@Nerdwriter1", channelId = "UCJkMlOu7faDgqh4PfzbpLdg", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-likestoriesofold", "Like Stories of Old", "@LikeStoriesofOld", channelId = "UCs7nPQIEba0T3tGOWWsZpJQ", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-knowingbetter", "Knowing Better", "@KnowingBetter", channelId = "UC8XjmAEDVZSCQjI150cb4QA", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-usefulcharts", "UsefulCharts", "@UsefulCharts", channelId = "UC7o-UFkoAPCoKxpKOfrs4zQ", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-robwords", "RobWords", "@RobWords", channelId = "UC4a9LfdavRlVMaSSWFdIciA", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-mattdavella", "Matt D'Avella", "@mattdavella", channelId = "UCJ24N4O0bP7LGLBDvye7oCA", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-aliabdaal", "Ali Abdaal", "@aliabdaal", channelId = "UCoOae5nYA7VqaXzerajD0lg", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-nathanieldrew", "Nathaniel Drew", "@nathanieldrew", channelId = "UCrdWRLq10OHuy7HmSckV3Vg", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-zaixiaxiaosu", "在下小苏", "@Zaixiaxiaosu", channelId = "UCSHueq2AuEex_3zd5US8isw", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh--2", "左手+", "@左手", channelId = "UCvqg0fyR1cE_PsuFEgKJpgg", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh--3", "小潮院长", "@小潮院长", channelId = "UCbV9gFFSk2ypYO1CbEgLa8w", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh--4", "先看评测", "@先看评测", channelId = "UCf4YPrRO2clAH-zJcomJaGw", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-3ctim", "3cTim", "@3ctim", channelId = "UCmoOnxeTHUcUBWFNSUR8HvQ", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-ansforce", "曲博科技教室 Dr. J Class", "@ansforce", channelId = "UCq8Xi8muhehxRMIK76I1jog", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-panscitw", "PanSci", "@PanScitw", channelId = "UCuHHKbwC0TWjeqxbqdO-N_g", language = PoolLanguage.ZH, category = PoolCategory.TECH),
            SeedChannel("zh-mrwaterdrop", "清流君", "@MrWaterDrop", channelId = "UCeTLfPD7thTMabtL7w87Aug", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-betty-wu", "吳淡如人生實用商學院（Official官方唯一頻道）", "@betty_wu", channelId = "UCpS4-y41qIXUhrFZC5qRDXQ", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh--5", "美股研究社", "@美股研究社", channelId = "UC1ZHl6yHVQh579wq89_PoEA", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh--6", "付鹏的财经世界", "@付鹏的财经世界", channelId = "UCb_4xq1KgaYkGtxpjkoZrtQ", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh--7", "怪老子理財", "@怪老子理財", channelId = "UCHoVUKVrf06pEckxG87SSsg", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-macromicro-tw", "MacroMicro財經M平方", "@MacroMicro_tw", channelId = "UC6LU7FUBvbFCh_cQasrHZ_Q", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-yp-finance", "YP-Finance", "@YP-Finance", channelId = "UC1-YhceYCjzAdCpfddUZtwg", language = PoolLanguage.ZH, category = PoolCategory.FINANCE),
            SeedChannel("zh-dachien", "黃大謙", "@DaChien", channelId = "UCgDQKFV2rMNzTE8Y3rHMVbQ", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-dianxixiaoge", "Dianxi Xiaoge", "@dianxixiaoge", channelId = "UCQG_fzADCunBTV1KwjkfAQQ", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("zh-jerrykowal1007", "Jerry Kowal 郭杰瑞", "@jerrykowal1007", channelId = "UCfIbForcbE83cxm8MScOTlQ", language = PoolLanguage.ZH, category = PoolCategory.HUMANITIES),
            SeedChannel("en-fireship", "Fireship", "@Fireship", channelId = "UCsBjURrPoezykLs9EqgamOA", language = PoolLanguage.EN, category = PoolCategory.TECH),
            SeedChannel("en-markmeldrum", "Mark Meldrum", "@MarkMeldrum", channelId = "UCAHr-sT0AjrD3sBwr1eRUNg", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-dividenddata", "Dividend Data", "@DividendData", channelId = "UCZ5V5HyAvkFrjsWkANqXscQ", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-andreijikh", "Andrei Jikh", "@AndreiJikh", channelId = "UCGy7SkBjcIAgTiwkXEtPnYg", language = PoolLanguage.EN, category = PoolCategory.FINANCE),
            SeedChannel("en-thearmchairhistorian", "The Armchair Historian", "@TheArmchairHistorian", channelId = "UCeUJFQ0D9qs6aVNyUt9fkeQ", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("en-beaumiles", "Beau Miles", "@BeauMiles", channelId = "UCm325cMiw9B15xl22_gr6Dw", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES),
            SeedChannel("obs-ai-superdomain", "AI超元域", "@AIsuperdomain", language = PoolLanguage.ZH, category = PoolCategory.TECH, tier = PoolTier.OBSERVE),
            SeedChannel("obs-wizard-finance", "巫师财经", null, language = PoolLanguage.ZH, category = PoolCategory.FINANCE, tier = PoolTier.OBSERVE),
            SeedChannel("obs-neo", "neo", "@neoexplains", language = PoolLanguage.EN, category = PoolCategory.HUMANITIES, tier = PoolTier.OBSERVE),
            SeedChannel("obs-bulianglin", "不良林", null, language = PoolLanguage.ZH, category = PoolCategory.TECH, tier = PoolTier.OBSERVE),
        )

    val formal: List<SeedChannel> get() = channels.filter { it.tier == PoolTier.FORMAL }

    val observe: List<SeedChannel> get() = channels.filter { it.tier == PoolTier.OBSERVE }

    /** 正式池中身份待核（handle/channelId 均空）者：占正式名额、不进供给，核实后补身份即自动进。 */
    val pendingIdentity: List<SeedChannel> get() = formal.filter { !it.identityVerified }

    /** 只有身份已核（handle 或 channelId）的正式池频道进供给。 */
    val supplyReady: List<SeedChannel> get() = formal.filter { it.identityVerified }

    /** 池成员判定(channelId/handle/频道名),供首页隔离与真实来源标签,不依赖 origins 是否被覆盖。 */
    fun isPoolChannel(channelId: String, channelHandle: String?, channelName: String): Boolean {
        val handle = channelHandle?.trim()?.removePrefix("/")?.lowercase()
        return channels.any {
            (it.channelId != null && it.channelId == channelId) ||
                (it.handle != null && handle != null && it.handle.lowercase() == handle) ||
                it.displayName == channelName
        }
    }
}
