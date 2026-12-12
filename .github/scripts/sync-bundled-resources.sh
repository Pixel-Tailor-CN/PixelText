#!/usr/bin/env bash
# 从 Hub 的 v2 清单同步内置规则、模型、词表与契约，避免发版包混入旧版 v1 资源。
# 发版工作流必须复用该脚本；所有校验通过后才覆盖 app/src/main/assets。
set -euo pipefail

BASE_URL="${PIXEL_TEXT_HUB_BASE_URL:-https://pixeltext.api.mystery0.vip}"
BASE_URL="${BASE_URL%/}"
ASSETS_DIR="${ASSETS_DIR:-app/src/main/assets}"
MODEL_CONTRACT_VERSION="${MODEL_CONTRACT_VERSION:-2}"

WORK_DIR=""
STAGING_DIR=""
BACKUP_DIR=""
SWAP_STATE="idle"
ROLLBACK_FAILED=0

# 恢复失败必须显式记录，不能吞掉，否则会丢失唯一可用的备份。
rollback() {
  local name
  for name in "${TARGET_FILES[@]}"; do
    if [[ "${TARGET_EXISTED[$name]}" == "1" ]]; then
      if [[ -e "${BACKUP_DIR}/${name}" ]]; then
        if ! mv -fT -- "${BACKUP_DIR}/${name}" "${ASSETS_DIR%/}/${name}"; then
          ROLLBACK_FAILED=1
          echo "rollback failed name=${name} backup_dir=${BACKUP_DIR}" >&2
        fi
      fi
    else
      if ! rm -f -- "${ASSETS_DIR%/}/${name}"; then
        ROLLBACK_FAILED=1
        echo "rollback failed name=${name} backup_dir=${BACKUP_DIR}" >&2
      fi
    fi
  done
}

cleanup() {
  if [[ "$SWAP_STATE" == "swapping" ]]; then
    rollback
  fi
  if [[ -n "$BACKUP_DIR" ]]; then
    if [[ "$ROLLBACK_FAILED" -eq 0 ]]; then
      rm -rf "$BACKUP_DIR"
    else
      echo "backup preserved due to incomplete rollback backup_dir=${BACKUP_DIR}" >&2
    fi
  fi
  if [[ -n "$STAGING_DIR" ]]; then rm -rf "$STAGING_DIR"; fi
  if [[ -n "$WORK_DIR" ]]; then rm -rf "$WORK_DIR"; fi
  return 0
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

fail() {
  echo "resource sync failed reason=$1" >&2
  exit 1
}

# 与 app/build.gradle.kts 的 versionCode 保持一致。
if [[ -z "${APP_VERSION_CODE:-}" ]]; then
  APP_VERSION_CODE="$(git rev-list HEAD --count)" || fail "version code unavailable"
fi

[[ "$APP_VERSION_CODE" =~ ^[1-9][0-9]*$ ]] || fail "invalid app version code value=${APP_VERSION_CODE}"
[[ "$MODEL_CONTRACT_VERSION" == "2" ]] || fail "unsupported model contract version value=${MODEL_CONTRACT_VERSION}"
[[ "$BASE_URL" == http://* || "$BASE_URL" == https://* ]] || fail "invalid hub base url"

# 下载只允许与 Hub 协议一致的目标，避免重定向降级。
CURL_PROTO=(--proto =https --proto-redir =https)
if [[ "$BASE_URL" != https://* ]]; then
  CURL_PROTO=(--proto =https,http --proto-redir =https,http)
fi

MANIFEST_URL="${BASE_URL}/api/v2/resources/manifest?appVersionCode=${APP_VERSION_CODE}&modelContractVersion=${MODEL_CONTRACT_VERSION}"

echo "resource sync started base_url=${BASE_URL} app_version_code=${APP_VERSION_CODE} model_contract_version=${MODEL_CONTRACT_VERSION}"

# 先完成清单请求与结构校验；失败时不创建目标目录。
WORK_DIR="$(mktemp -d)"
MANIFEST_FILE="${WORK_DIR}/manifest.json"

echo "fetching resource manifest app_version_code=${APP_VERSION_CODE} model_contract_version=${MODEL_CONTRACT_VERSION}"
manifest_rc=0
curl -fsSL --globoff "${CURL_PROTO[@]}" --retry 10 --connect-timeout 30 --max-time 60 \
  -H "Accept: application/json" \
  "$MANIFEST_URL" \
  -o "$MANIFEST_FILE" 2>/dev/null || manifest_rc=$?
if [[ "$manifest_rc" -ne 0 ]]; then
  fail "manifest fetch failed exit_code=${manifest_rc}"
fi

# 严格校验 v2 清单结构，任何字段缺失或类型不符都视为服务端契约不兼容。
jq -e --argjson versionCode "$APP_VERSION_CODE" --argjson contractVersion "$MODEL_CONTRACT_VERSION" '
  def is_int: type == "number" and (. == floor);
  def nonempty_string: type == "string" and length > 0;
  def sha256_hex: type == "string" and test("^[0-9a-fA-F]{64}$");
  def artifact:
    type == "object" and
    (.downloadUrl | nonempty_string) and
    (.sha256 | sha256_hex) and
    (.sizeBytes | is_int and . > 0);
  (.rules | type == "object") and
  (.rules.version | nonempty_string) and
  (.rules | artifact) and
  (.rules.minAppVersionCode | is_int and . >= 0 and . <= $versionCode) and
  (.spamModel | type == "object") and
  (.spamModel.version | nonempty_string) and
  (.spamModel.modelContractVersion | is_int and . == $contractVersion) and
  (.spamModel.preprocessingVersion == "unicode-codepoint-v2") and
  (.spamModel.personalParameterVersion == "linear-head-v1") and
  (.spamModel.featureCompatibilityId | sha256_hex) and
  (.spamModel.minAppVersionCode | is_int and . >= 0 and . <= $versionCode) and
  (.spamModel.model | artifact) and
  (.spamModel.vocab | artifact) and
  (.spamModel.contract | artifact)
' "$MANIFEST_FILE" > /dev/null || fail "invalid v2 resource manifest"

RULES_VERSION="$(jq -er '.rules.version' "$MANIFEST_FILE")"
RULES_URL="$(jq -er '.rules.downloadUrl' "$MANIFEST_FILE")"
RULES_SHA256="$(jq -er '.rules.sha256' "$MANIFEST_FILE")"
RULES_SIZE="$(jq -er '.rules.sizeBytes' "$MANIFEST_FILE")"

SPAM_MODEL_VERSION="$(jq -er '.spamModel.version' "$MANIFEST_FILE")"
MANIFEST_FEATURE_ID="$(jq -er '.spamModel.featureCompatibilityId' "$MANIFEST_FILE")"

MODEL_URL="$(jq -er '.spamModel.model.downloadUrl' "$MANIFEST_FILE")"
MODEL_SHA256="$(jq -er '.spamModel.model.sha256' "$MANIFEST_FILE")"
MODEL_SIZE="$(jq -er '.spamModel.model.sizeBytes' "$MANIFEST_FILE")"

VOCAB_URL="$(jq -er '.spamModel.vocab.downloadUrl' "$MANIFEST_FILE")"
VOCAB_SHA256="$(jq -er '.spamModel.vocab.sha256' "$MANIFEST_FILE")"
VOCAB_SIZE="$(jq -er '.spamModel.vocab.sizeBytes' "$MANIFEST_FILE")"

CONTRACT_URL="$(jq -er '.spamModel.contract.downloadUrl' "$MANIFEST_FILE")"
CONTRACT_SHA256="$(jq -er '.spamModel.contract.sha256' "$MANIFEST_FILE")"
CONTRACT_SIZE="$(jq -er '.spamModel.contract.sizeBytes' "$MANIFEST_FILE")"

mkdir -p "$ASSETS_DIR"
STAGING_DIR="$(mktemp -d "${ASSETS_DIR%/}/.resource-sync.XXXXXX")"

resolve_url() {
  local url="$1"
  if [[ "$url" == http://* || "$url" == https://* ]]; then
    printf '%s\n' "$url"
  else
    printf '%s/%s\n' "$BASE_URL" "${url#/}"
  fi
}

download_artifact() {
  local name="$1"
  local url="$2"
  local target="$3"
  local expected_sha256="$4"
  local expected_size="$5"
  local artifact_url
  local actual_size
  local actual_sha256
  local download_rc=0

  artifact_url="$(resolve_url "$url")"
  # 下载地址带签名查询参数，日志只保留路径部分。
  echo "downloading name=${name} url=${artifact_url%%\?*}"
  curl -fsSL --globoff "${CURL_PROTO[@]}" --retry 10 --connect-timeout 30 --max-time 180 \
    "$artifact_url" -o "$target" 2>/dev/null || download_rc=$?
  if [[ "$download_rc" -ne 0 ]]; then
    fail "${name} download failed exit_code=${download_rc}"
  fi

  actual_size="$(wc -c < "$target" | tr -d '[:space:]')"
  [[ "$actual_size" == "$expected_size" ]] || fail "${name} size mismatch expected=${expected_size} actual=${actual_size}"

  actual_sha256="$(sha256sum "$target" | awk '{print $1}')"
  [[ "$actual_sha256" == "${expected_sha256,,}" ]] || fail "${name} sha256 mismatch expected=${expected_sha256} actual=${actual_sha256}"

  echo "downloaded name=${name} size=${actual_size} sha256=${actual_sha256}"
}

STAGED_RULES="${STAGING_DIR}/rules.json"
STAGED_MODEL="${STAGING_DIR}/spam_classifier.tflite"
STAGED_VOCAB="${STAGING_DIR}/vocab.txt"
STAGED_CONTRACT="${STAGING_DIR}/model_contract.json"
STAGED_VERSIONS="${STAGING_DIR}/bundled_resource_versions.json"

echo "staging artifacts dir=${STAGING_DIR}"
download_artifact "rules" "$RULES_URL" "$STAGED_RULES" "$RULES_SHA256" "$RULES_SIZE"
download_artifact "spam model" "$MODEL_URL" "$STAGED_MODEL" "$MODEL_SHA256" "$MODEL_SIZE"
download_artifact "vocab" "$VOCAB_URL" "$STAGED_VOCAB" "$VOCAB_SHA256" "$VOCAB_SIZE"
download_artifact "model contract" "$CONTRACT_URL" "$STAGED_CONTRACT" "$CONTRACT_SHA256" "$CONTRACT_SIZE"

# 与客户端 MessageParser 一致，拒绝空规则、缺失字段和不可编译结构。
jq -e '
  def is_int: type == "number" and (. == floor);
  def nonempty_string: type == "string" and length > 0;
  def fast_fail_ok:
    type == "object" and
    ((has("sender_equals") | not) or (.sender_equals == null) or (.sender_equals | type == "string")) and
    ((has("signature_equals") | not) or (.signature_equals == null) or (.signature_equals | type == "string")) and
    ((has("keywords") | not) or ((.keywords | type == "array") and (.keywords | all(.[]; type == "string"))));
  def rule_ok:
    type == "object" and
    (.id | nonempty_string) and
    (.target_card | nonempty_string) and
    ((has("priority") | not) or (.priority | is_int and . >= -2147483648 and . <= 2147483647)) and
    ((has("fast_fail") | not) or (.fast_fail == null) or (.fast_fail | fast_fail_ok)) and
    ((has("data_usage_status") | not) or (.data_usage_status == null) or (.data_usage_status == "NORMAL" or .data_usage_status == "LOW" or .data_usage_status == "EXHAUSTED")) and
    ((.conditions | type) == "object") and
    (.conditions.content_regex | nonempty_string);
  (type == "object") and
  (.rules | type == "array" and length > 0) and
  (.rules | all(.[]; rule_ok))
' "$STAGED_RULES" > /dev/null || fail "rules.json content invalid"

# 与 Java BufferedReader.readLine 语义一致：通用换行、逐行去掉行尾 \n。
python3 - "$STAGED_VOCAB" <<'PY' || fail "vocab.txt content invalid"
import sys

path = sys.argv[1]
with open(path, "r", encoding="utf-8", newline=None) as handle:
    tokens = [line[:-1] if line.endswith("\n") else line for line in handle]
if not tokens:
    raise SystemExit("vocab.txt is empty")
if tokens[0] != "[UNK]":
    raise SystemExit("vocab.txt first token must be [UNK]")
if len(tokens) != len(set(tokens)):
    raise SystemExit("vocab.txt contains duplicate tokens")
for token in tokens[1:]:
    if len(token) != 1:
        raise SystemExit("vocab.txt token is not a single code point")
PY

ACTUAL_MODEL_SIZE="$(wc -c < "$STAGED_MODEL" | tr -d '[:space:]')"
ACTUAL_MODEL_SHA="$(sha256sum "$STAGED_MODEL" | awk '{print $1}')"
ACTUAL_VOCAB_SIZE="$(wc -c < "$STAGED_VOCAB" | tr -d '[:space:]')"
ACTUAL_VOCAB_SHA="$(sha256sum "$STAGED_VOCAB" | awk '{print $1}')"
EXPECTED_FEATURE_ID="$(printf '%s:%s' "$ACTUAL_MODEL_SHA" "$ACTUAL_VOCAB_SHA" | sha256sum | awk '{print $1}')"

# 与客户端 ModelContract 一致，完整校验运行时契约；契约内哈希必须严格小写。
jq -e \
  --argjson modelSize "$ACTUAL_MODEL_SIZE" \
  --arg modelSha "$ACTUAL_MODEL_SHA" \
  --argjson vocabSize "$ACTUAL_VOCAB_SIZE" \
  --arg vocabSha "$ACTUAL_VOCAB_SHA" \
  --arg manifestFeatureId "$MANIFEST_FEATURE_ID" \
  --arg expectedFeatureId "$EXPECTED_FEATURE_ID" '
    def is_int: type == "number" and (. == floor);
    def is_sha: type == "string" and test("^[a-f0-9]{64}$");
    def tensor($dtype; $shape):
      type == "object" and
      (.dtype == $dtype) and
      ((.shape | type == "array") and (.shape | all(.[]; is_int)) and (.shape == $shape));
    def check_tensors($actual; $expected):
      all($expected | keys[]; . as $key | ($actual[$key] | tensor($expected[$key].dtype; $expected[$key].shape)));
    def check_signature($inputs; $outputs):
      type == "object" and
      ((.inputs | type) == "object") and
      ((.outputs | type) == "object") and
      ((.inputs | keys) == ($inputs | keys)) and
      ((.outputs | keys) == ($outputs | keys)) and
      check_tensors(.inputs; $inputs) and
      check_tensors(.outputs; $outputs);

    . as $c |
    ($c.modelContractVersion | is_int and . == 2) and
    ($c.preprocessingVersion == "unicode-codepoint-v2") and
    ($c.personalParameterVersion == "linear-head-v1") and
    ($c.model.sizeBytes | is_int and . > 0 and . == $modelSize) and
    ($c.model.sha256 | is_sha and . == $modelSha) and
    ($c.vocab.sizeBytes | is_int and . > 0 and . == $vocabSize) and
    ($c.vocab.sha256 | is_sha and . == $vocabSha) and
    ($c.featureCompatibilityId | is_sha and . == $manifestFeatureId and . == $expectedFeatureId) and
    ($c.personalTraining.learningRate | type == "number" and . >= 1.401298464324817e-45 and . <= 1) and
    ($c.personalTraining.regularization | type == "number" and . >= 0 and . <= 10) and
    ($c.personalTraining.epochs | is_int and . >= 1 and . <= 100) and
    ($c.publicDecisionThreshold | type == "number" and . == 0.7) and
    ($c.inputEncoding.paddingId | is_int and . == 0) and
    ($c.inputEncoding.unknownTokenId | is_int and . == 1) and
    ($c.inputEncoding.truncate == false) and
    ($c.inputEncoding.whitespaceCodePoints | type == "array" and all(.[]; is_int) and . == [9, 10, 11, 12, 13, 28, 29, 30, 31, 32, 133, 160, 5760, 8192, 8193, 8194, 8195, 8196, 8197, 8198, 8199, 8200, 8201, 8202, 8232, 8233, 8239, 8287, 12288]) and
    ($c.runtime.operators == "TFLITE_BUILTINS") and
    ($c.signatures | type == "object") and
    (($c.signatures | keys | sort) == ["infer_personal", "infer_public", "reset_personal", "train_personal"]) and
    (
      ($c.signatures.reset_personal.outputs.parameters.shape[0]) as $parameterCount |
      ($parameterCount | is_int) and
      ($parameterCount >= 1 and $parameterCount <= 65536) and
      ($c.signatures.infer_public | check_signature(
        {tokens: {dtype: "int32", shape: [1, -1]}};
        {score: {dtype: "float32", shape: [1, 1]}}
      )) and
      ($c.signatures.infer_personal | check_signature(
        {tokens: {dtype: "int32", shape: [1, -1]}, parameters: {dtype: "float32", shape: [$parameterCount]}};
        {score: {dtype: "float32", shape: [1, 1]}}
      )) and
      ($c.signatures.train_personal | check_signature(
        {tokens: {dtype: "int32", shape: [1, -1]}, parameters: {dtype: "float32", shape: [$parameterCount]}, label: {dtype: "float32", shape: [1, 1]}, learning_rate: {dtype: "float32", shape: []}, regularization: {dtype: "float32", shape: []}};
        {parameters: {dtype: "float32", shape: [$parameterCount]}}
      )) and
      ($c.signatures.reset_personal | check_signature(
        {};
        {parameters: {dtype: "float32", shape: [$parameterCount]}, vocab_size: {dtype: "int32", shape: []}}
      ))
    )
  ' "$STAGED_CONTRACT" > /dev/null || fail "model contract mismatch"

jq -n \
  --arg rulesVersion "$RULES_VERSION" \
  --arg spamModelVersion "$SPAM_MODEL_VERSION" \
  '{rulesVersion: $rulesVersion, spamModelVersion: $spamModelVersion}' \
  > "$STAGED_VERSIONS"

# 校验全部通过后，备份 5 个目标文件再原子替换；失败时恢复原状。
TARGET_FILES=(rules.json spam_classifier.tflite vocab.txt model_contract.json bundled_resource_versions.json)
BACKUP_DIR="$(mktemp -d "${ASSETS_DIR%/}/.resource-backup.XXXXXX")"
declare -A TARGET_EXISTED=()

for name in "${TARGET_FILES[@]}"; do
  if [[ -e "${ASSETS_DIR%/}/${name}" ]]; then
    TARGET_EXISTED["$name"]=1
    cp -p "${ASSETS_DIR%/}/${name}" "${BACKUP_DIR}/${name}" || fail "backup failed name=${name}"
  else
    TARGET_EXISTED["$name"]=0
  fi
done

SWAP_STATE="swapping"
for name in "${TARGET_FILES[@]}"; do
  if ! mv -fT -- "${STAGING_DIR}/${name}" "${ASSETS_DIR%/}/${name}"; then
    rollback
    SWAP_STATE="idle"
    fail "atomic replace failed name=${name}"
  fi
done
SWAP_STATE="committed"

echo "resource sync completed rules_version=${RULES_VERSION} spam_model_version=${SPAM_MODEL_VERSION} feature_compatibility_id=${EXPECTED_FEATURE_ID}"
