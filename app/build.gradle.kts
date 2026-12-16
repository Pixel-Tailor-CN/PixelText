import com.mikepenz.aboutlibraries.plugin.BaseAboutLibrariesTask
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.security.MessageDigest

plugins {
    alias(libs.plugins.aboutlibraries)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val packageName = "vip.mystery0.pixel.text"
val gitVersionCode: Int = providers.exec {
    commandLine(
        "git",
        "rev-list",
        "HEAD",
        "--count"
    )
}.standardOutput.asText.get().trim().toInt()
val gitVersionName: String =
    providers.exec {
        commandLine(
            "git",
            "rev-parse",
            "--short=8",
            "HEAD"
        )
    }.standardOutput.asText.get().trim()
val appVersionName: String = libs.versions.app.version.get()

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
    }
}

android {
    namespace = packageName
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = packageName
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = gitVersionCode
        versionName = appVersionName
        ndk {
            //noinspection ChromeOsAbiSupport
            abiFilters += "arm64-v8a"
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    signingConfigs {
        create("sign")
    }
    buildTypes {
        debug {
            ndk {
                // 模拟器使用原生 x86_64 库，避免通过 ARM 转译运行模型。
                abiFilters += "x86_64"
            }
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = ".d$gitVersionCode.$gitVersionName"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            versionNameSuffix = ".r$gitVersionCode.$gitVersionName"
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        checkReleaseBuilds = false
    }
    @Suppress("UnstableApiUsage")
    androidResources {
        localeFilters.add("en")
        localeFilters.add("zh-rCN")
        noCompress += "tflite"
    }
    bundle {
        language {
            // 适配应用内语言切换与 Per-App Language，避免 Play 分包裁剪另一套语言资源。
            enableSplit = false
        }
    }
}

dependencies {
    implementation(libs.aboutlibraries.compose.m3)
    implementation(libs.re2j)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.material.components)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.material.icons.core)
    implementation(libs.material.icons.extended)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui.compose)
    implementation(libs.jsoup)
    implementation(libs.ezvcard)
    implementation(libs.androidx.webkit)

    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)

    implementation(libs.tensorflow.lite)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.moshi)
    implementation(libs.moshi)
    implementation(libs.zip4j)
    implementation(libs.smartspacer.sdk.plugin)
    ksp(libs.androidx.room.compiler)
    ksp(libs.moshi.kotlin.codegen)

    testImplementation(libs.junit)
}

// 将仓库中已有原文转换成插件配置，避免再维护一份转义后的许可证正文。
val generatedNotices = layout.buildDirectory.dir("generated/openSourceNotices")
val generateOpenSourceNotices = tasks.register("generateOpenSourceNotices") {
    description = "根据仓库许可原文生成开源声明资源"
    // doLast 只能捕获局部值；引用脚本顶层属性会让配置缓存序列化脚本对象。
    val noticeRoot = rootProject.layout.projectDirectory.asFile
    val noticeMetadata = rootProject.file("config/open-source/notices.json")
    val licenseOverrides = rootProject.file("config/open-source/license-overrides.json")
    val outputDir = generatedNotices
    inputs.file(noticeMetadata)
    inputs.file(licenseOverrides)
    inputs.files(rootProject.fileTree("docs/licenses") { exclude("*.md") })
    inputs.file(rootProject.file("app/src/main/assets/licenses/re2j-LICENSE.txt"))
    outputs.dir(outputDir)
    doLast {
        @Suppress("UNCHECKED_CAST")
        val entries = JsonSlurper().parse(noticeMetadata, "UTF-8") as List<Map<String, Any>>
        val output = outputDir.get().asFile
        output.deleteRecursively()
        val libraries = output.resolve("libraries").apply { mkdirs() }
        val licenses = output.resolve("licenses").apply { mkdirs() }
        // 个别 POM 使用非 SPDX 名称；按插件生成的 ID 补上已有的上游原文。
        @Suppress("UNCHECKED_CAST")
        val overrides = JsonSlurper().parse(licenseOverrides, "UTF-8") as List<Map<String, String>>
        overrides.forEach { entry ->
            val license = entry.filterKeys { it != "source" }.toMutableMap()
            license["content"] = noticeRoot.resolve(entry.getValue("source")).readText(Charsets.UTF_8)
            licenses.resolve("${entry.getValue("hash")}.json").writeText(JsonOutput.toJson(license), Charsets.UTF_8)
        }
        entries.forEach { entry ->
            val id = entry.getValue("uniqueId") as String
            val key = "pixeltext-" + id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            @Suppress("UNCHECKED_CAST")
            val files = entry.getValue("noticeFiles") as List<String>
            val content = buildString {
                (entry["copyright"] as? String)?.let { append(it).append("\n\n") }
                files.forEach { path ->
                    append("===== ").append(path.substringAfterLast('/')).append(" =====\n\n")
                    append(noticeRoot.resolve(path).readText(Charsets.UTF_8)).append("\n\n")
                }
            }
            val library = entry.filterKeys { it != "noticeFiles" && it != "copyright" }.toMutableMap()
            library["licenses"] = listOf(key)
            libraries.resolve("$key.json").writeText(JsonOutput.toJson(library), Charsets.UTF_8)
            licenses.resolve("$key.json").writeText(JsonOutput.toJson(mapOf(
                "hash" to key,
                "name" to "原始许可与版权声明",
                "content" to content,
            )), Charsets.UTF_8)
        }
    }
}

// 构建期校验内置资源与 v2 契约一致，避免发版包混入旧模型或旧词表。
val verifyBundledAssets = tasks.register("verifyBundledAssets") {
    description = "校验内置规则、模型、词表与 v2 契约一致"
    group = "verification"
    val assetsDir = layout.projectDirectory.dir("src/main/assets").asFile
    val rulesFile = assetsDir.resolve("rules.json")
    val contractFile = assetsDir.resolve("model_contract.json")
    val modelFile = assetsDir.resolve("spam_classifier.tflite")
    val vocabFile = assetsDir.resolve("vocab.txt")
    val markerFile = layout.buildDirectory.file("generated/verifyBundledAssets/verified.txt")
    inputs.file(rulesFile)
    inputs.file(contractFile)
    inputs.file(modelFile)
    inputs.file(vocabFile)
    outputs.file(markerFile)
    doLast {
        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
        fun sha256(text: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(text.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        // 只接受 JSON 整数类型；小数不能被截断放行。
        fun strictLong(value: Any?, field: String): Long {
            require(value is Int || value is Long || value is java.math.BigInteger) {
                "$field must be an integer"
            }
            val parsed = value.toString().toLongOrNull()
            require(parsed != null) { "$field is out of range" }
            return parsed
        }
        fun numberValue(map: Map<*, *>, key: String, field: String): Double {
            val value = map[key]
            require(value is Number) { "$field.$key must be a number" }
            return value.toDouble()
        }
        fun checkTensor(
            container: Map<*, *>,
            key: String,
            dtype: String,
            shape: List<Long>,
            field: String,
        ) {
            val tensor = container[key] as? Map<*, *>
                ?: throw IllegalArgumentException("$field.$key is missing")
            require(tensor["dtype"] == dtype) { "$field.$key.dtype mismatch" }
            val rawShape = tensor["shape"] as? List<*>
                ?: throw IllegalArgumentException("$field.$key.shape is missing")
            val actual = rawShape.mapIndexed { index, value ->
                strictLong(value, "$field.$key.shape[$index]")
            }
            require(actual == shape) { "$field.$key.shape mismatch" }
        }
        fun checkSignature(
            signatures: Map<*, *>,
            name: String,
            inputs: Map<String, Pair<String, List<Long>>>,
            outputs: Map<String, Pair<String, List<Long>>>,
        ) {
            val signature = signatures[name] as? Map<*, *>
                ?: throw IllegalArgumentException("signature $name is missing")
            val actualInputs = signature["inputs"] as? Map<*, *>
                ?: throw IllegalArgumentException("signature $name inputs is missing")
            val actualOutputs = signature["outputs"] as? Map<*, *>
                ?: throw IllegalArgumentException("signature $name outputs is missing")
            require(actualInputs.keys.map { it.toString() }.toSet() == inputs.keys) {
                "signature $name inputs mismatch"
            }
            require(actualOutputs.keys.map { it.toString() }.toSet() == outputs.keys) {
                "signature $name outputs mismatch"
            }
            inputs.forEach { (key, spec) ->
                checkTensor(actualInputs, key, spec.first, spec.second, "$name.inputs")
            }
            outputs.forEach { (key, spec) ->
                checkTensor(actualOutputs, key, spec.first, spec.second, "$name.outputs")
            }
        }

        listOf(rulesFile, contractFile, modelFile, vocabFile).forEach { file ->
            require(file.isFile) { "bundled asset missing name=${file.name}" }
        }
        require(modelFile.length() > 0) { "spam_classifier.tflite is empty" }
        require(vocabFile.length() > 0) { "vocab.txt is empty" }

        val rulesRoot = JsonSlurper().parse(rulesFile, "UTF-8") as? Map<*, *>
        require(rulesRoot != null) { "rules.json is not a json object" }
        val rules = rulesRoot["rules"] as? List<*>
        require(rules != null && rules.isNotEmpty()) { "rules.json rules must be a non-empty array" }
        val dataUsageStatuses = setOf("NORMAL", "LOW", "EXHAUSTED")
        rules.forEachIndexed { index, item ->
            val rule = item as? Map<*, *>
                ?: throw IllegalArgumentException("rules[$index] is not an object")
            require((rule["id"] as? String)?.isNotEmpty() == true) {
                "rules[$index].id must be a non-empty string"
            }
            require((rule["target_card"] as? String)?.isNotEmpty() == true) {
                "rules[$index].target_card must be a non-empty string"
            }
            if (rule.containsKey("priority")) {
                val value = strictLong(rule["priority"], "rules[$index].priority")
                require(value in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) {
                    "rules[$index].priority is out of range"
                }
            }
            val fastFail = rule["fast_fail"]
            if (fastFail != null) {
                val fastFailMap = fastFail as? Map<*, *>
                    ?: throw IllegalArgumentException("rules[$index].fast_fail must be an object")
                require(fastFailMap["sender_equals"] == null || fastFailMap["sender_equals"] is String) {
                    "rules[$index].fast_fail.sender_equals must be a string"
                }
                require(fastFailMap["signature_equals"] == null || fastFailMap["signature_equals"] is String) {
                    "rules[$index].fast_fail.signature_equals must be a string"
                }
                if (fastFailMap.containsKey("keywords")) {
                    val keywords = fastFailMap["keywords"]
                    require(keywords is List<*> && keywords.all { it is String }) {
                        "rules[$index].fast_fail.keywords must be a string array"
                    }
                }
            }
            val status = rule["data_usage_status"]
            require(status == null || status in dataUsageStatuses) {
                "rules[$index].data_usage_status is invalid"
            }
            val conditions = rule["conditions"] as? Map<*, *>
                ?: throw IllegalArgumentException("rules[$index].conditions must be an object")
            val contentRegex = conditions["content_regex"] as? String
            require(contentRegex != null && contentRegex.isNotEmpty()) {
                "rules[$index].conditions.content_regex must be a non-empty string"
            }
            Regex(contentRegex)
        }

        val contract = JsonSlurper().parse(contractFile, "UTF-8") as? Map<*, *>
        require(contract != null) { "model_contract.json is not a json object" }
        require(strictLong(contract["modelContractVersion"], "modelContractVersion") == 2L) {
            "modelContractVersion must be 2"
        }
        require(contract["preprocessingVersion"] == "unicode-codepoint-v2") {
            "preprocessingVersion mismatch"
        }
        require(contract["personalParameterVersion"] == "linear-head-v1") {
            "personalParameterVersion mismatch"
        }

        val modelSpec = contract["model"] as? Map<*, *>
            ?: throw IllegalArgumentException("contract model is missing")
        val vocabSpec = contract["vocab"] as? Map<*, *>
            ?: throw IllegalArgumentException("contract vocab is missing")
        val modelSha = sha256(modelFile)
        val vocabSha = sha256(vocabFile)
        val modelSize = strictLong(modelSpec["sizeBytes"], "model.sizeBytes")
        require(modelSize > 0) { "model.sizeBytes must be positive" }
        require(modelSize == modelFile.length()) { "model size mismatch" }
        val contractModelSha = modelSpec["sha256"] as? String
            ?: throw IllegalArgumentException("model.sha256 is missing")
        require(contractModelSha.matches(Regex("[a-f0-9]{64}"))) {
            "model.sha256 must be lowercase hex"
        }
        require(contractModelSha == modelSha) { "model sha256 mismatch" }
        val vocabSize = strictLong(vocabSpec["sizeBytes"], "vocab.sizeBytes")
        require(vocabSize > 0) { "vocab.sizeBytes must be positive" }
        require(vocabSize == vocabFile.length()) { "vocab size mismatch" }
        val contractVocabSha = vocabSpec["sha256"] as? String
            ?: throw IllegalArgumentException("vocab.sha256 is missing")
        require(contractVocabSha.matches(Regex("[a-f0-9]{64}"))) {
            "vocab.sha256 must be lowercase hex"
        }
        require(contractVocabSha == vocabSha) { "vocab sha256 mismatch" }

        val featureId = contract["featureCompatibilityId"] as? String
            ?: throw IllegalArgumentException("featureCompatibilityId is missing")
        require(featureId.matches(Regex("[a-f0-9]{64}"))) {
            "featureCompatibilityId must be lowercase hex"
        }
        require(featureId == sha256("$modelSha:$vocabSha")) {
            "featureCompatibilityId does not match artifact hashes"
        }

        val training = contract["personalTraining"] as? Map<*, *>
            ?: throw IllegalArgumentException("personalTraining is missing")
        val learningRate = numberValue(training, "learningRate", "personalTraining").toFloat()
        require(learningRate.isFinite() && learningRate > 0f && learningRate <= 1f) {
            "personalTraining.learningRate is invalid"
        }
        val regularization = numberValue(training, "regularization", "personalTraining").toFloat()
        require(regularization.isFinite() && regularization in 0f..10f) {
            "personalTraining.regularization is invalid"
        }
        val epochs = strictLong(training["epochs"], "personalTraining.epochs")
        require(epochs in 1L..100L) { "personalTraining.epochs is out of range" }
        val threshold = numberValue(contract, "publicDecisionThreshold", "contract").toFloat()
        require(threshold == 0.7f) { "publicDecisionThreshold must be 0.7" }

        val encoding = contract["inputEncoding"] as? Map<*, *>
            ?: throw IllegalArgumentException("inputEncoding is missing")
        require(strictLong(encoding["paddingId"], "inputEncoding.paddingId") == 0L) {
            "inputEncoding.paddingId must be 0"
        }
        require(strictLong(encoding["unknownTokenId"], "inputEncoding.unknownTokenId") == 1L) {
            "inputEncoding.unknownTokenId must be 1"
        }
        require(encoding["truncate"] == false) { "inputEncoding.truncate must be false" }
        val whitespace = encoding["whitespaceCodePoints"] as? List<*>
            ?: throw IllegalArgumentException("inputEncoding.whitespaceCodePoints is missing")
        val whitespaceValues = whitespace.mapIndexed { index, value ->
            strictLong(value, "inputEncoding.whitespaceCodePoints[$index]")
        }
        val expectedWhitespace = listOf(
            9L, 10L, 11L, 12L, 13L, 28L, 29L, 30L, 31L, 32L, 133L, 160L, 5760L, 8192L, 8193L,
            8194L, 8195L, 8196L, 8197L, 8198L, 8199L, 8200L, 8201L, 8202L, 8232L, 8233L, 8239L,
            8287L, 12288L,
        )
        require(whitespaceValues == expectedWhitespace) { "whitespaceCodePoints mismatch" }

        val runtime = contract["runtime"] as? Map<*, *>
            ?: throw IllegalArgumentException("runtime is missing")
        require(runtime["operators"] == "TFLITE_BUILTINS") { "runtime.operators mismatch" }

        val signatures = contract["signatures"] as? Map<*, *>
            ?: throw IllegalArgumentException("signatures is missing")
        require(signatures.keys.map { it.toString() }.toSet() ==
            setOf("infer_public", "infer_personal", "train_personal", "reset_personal")) {
            "signature keys mismatch"
        }
        val reset = signatures["reset_personal"] as? Map<*, *>
            ?: throw IllegalArgumentException("reset_personal is missing")
        val resetOutputs = reset["outputs"] as? Map<*, *>
            ?: throw IllegalArgumentException("reset_personal outputs is missing")
        val resetParameters = resetOutputs["parameters"] as? Map<*, *>
            ?: throw IllegalArgumentException("reset_personal parameters is missing")
        val resetShape = resetParameters["shape"] as? List<*>
            ?: throw IllegalArgumentException("reset_personal parameters shape is missing")
        require(resetShape.size == 1) { "parameterCount shape must contain one element" }
        val parameterCount = strictLong(resetShape[0], "parameterCount")
        require(parameterCount in 1L..65536L) { "parameterCount is out of range" }
        val parameterShape = listOf(parameterCount)
        val tokenSpec = "int32" to listOf(1L, -1L)
        val scoreSpec = "float32" to listOf(1L, 1L)
        val parameterSpec = "float32" to parameterShape
        checkSignature(
            signatures,
            "infer_public",
            mapOf("tokens" to tokenSpec),
            mapOf("score" to scoreSpec),
        )
        checkSignature(
            signatures,
            "infer_personal",
            mapOf("tokens" to tokenSpec, "parameters" to parameterSpec),
            mapOf("score" to scoreSpec),
        )
        checkSignature(
            signatures,
            "train_personal",
            mapOf(
                "tokens" to tokenSpec,
                "parameters" to parameterSpec,
                "label" to ("float32" to listOf(1L, 1L)),
                "learning_rate" to ("float32" to emptyList<Long>()),
                "regularization" to ("float32" to emptyList<Long>()),
            ),
            mapOf("parameters" to parameterSpec),
        )
        checkSignature(
            signatures,
            "reset_personal",
            emptyMap(),
            mapOf(
                "parameters" to parameterSpec,
                "vocab_size" to ("int32" to emptyList<Long>()),
            ),
        )

        val tokens = vocabFile.readLines(Charsets.UTF_8)
        require(tokens.isNotEmpty()) { "vocab.txt is empty" }
        require(tokens.first() == "[UNK]") { "vocab.txt first token must be [UNK]" }
        require(tokens.size == tokens.toSet().size) { "vocab.txt contains duplicate tokens" }
        require(tokens.drop(1).all { it.codePointCount(0, it.length) == 1 }) {
            "vocab.txt tokens after [UNK] must be single code points"
        }

        val marker = markerFile.get().asFile
        marker.parentFile?.mkdirs()
        marker.writeText(
            buildString {
                appendLine("modelContractVersion=2")
                appendLine("modelSizeBytes=${modelFile.length()}")
                appendLine("modelSha256=$modelSha")
                appendLine("vocabSizeBytes=${vocabFile.length()}")
                appendLine("vocabSha256=$vocabSha")
                appendLine("featureCompatibilityId=$featureId")
            },
            Charsets.UTF_8
        )
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(verifyBundledAssets) }

aboutLibraries {
    collect {
        configPath.set(generatedNotices)
        // 不向 GitHub 查询库信息；SPDX 正文由插件在构建期获取并随 APK 打包。
        fetchRemoteLicense.set(false)
        fetchRemoteFunding.set(false)
        includePlatform.set(false)
    }
}
tasks.withType<BaseAboutLibrariesTask>().configureEach {
    dependsOn(generateOpenSourceNotices)
}

apply(from = rootProject.file("signing.gradle"))
