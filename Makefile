TARGET ?= juice-shop

JUICE_SHOP_PORT ?= 3001
DVWA_PORT ?= 4280
BENCH_HTTP_PORT ?= 5080

ifeq ($(TARGET),juice-shop)
  TARGET_URL := http://localhost:$(JUICE_SHOP_PORT)
  ZAP_TARGET_URL := http://juice-shop:3000
  TARGET_SERVICE := juice-shop
else ifeq ($(TARGET),dvwa)
  TARGET_URL := http://localhost:$(DVWA_PORT)
  ZAP_TARGET_URL := http://dvwa
  TARGET_SERVICE := dvwa
else ifeq ($(TARGET),wallhex-bench)
  TARGET_URL := http://localhost:$(BENCH_HTTP_PORT)
  ZAP_TARGET_URL := http://wallhex-bench:8080
  TARGET_SERVICE := wallhex-bench
else
  $(error Unknown TARGET '$(TARGET)', use juice-shop, dvwa or wallhex-bench)
endif

EVAL_DIR := evaluation
RESULTS_DIR := $(EVAL_DIR)/results/$(TARGET)
ZAP_DIR := $(EVAL_DIR)/zap/$(TARGET)
ZAP_SPIDER_PLAN := $(if $(wildcard $(EVAL_DIR)/zap/client-spider-$(TARGET).yaml),client-spider-$(TARGET).yaml,client-spider.yaml)
ZAP_SCAN_PLAN := $(if $(wildcard $(EVAL_DIR)/zap/har-scan-$(TARGET).yaml),har-scan-$(TARGET).yaml,har-scan.yaml)
WALLHEX_CONFIG := $(EVAL_DIR)/targets/$(TARGET).yaml
CRAWL_CONFIG := $(EVAL_DIR)/targets/$(TARGET)-crawl.yaml
TEST_CONFIG := $(EVAL_DIR)/targets/$(TARGET)-test.yaml
# Must match output.requestsFile in $(WALLHEX_CONFIG) and $(CRAWL_CONFIG), and engine.requestsFile in $(TEST_CONFIG).
WALLHEX_REQUESTS := $(RESULTS_DIR)/wallhex-requests.json
ZAP_HAR := $(ZAP_DIR)/client-spider.har
COMPARISON := $(RESULTS_DIR)/comparison.txt
GROUND_TRUTH := $(EVAL_DIR)/apps/$(TARGET)/ground-truth.yaml
FINDINGS := $(RESULTS_DIR)/findings.json
SCORE := $(RESULTS_DIR)/score.txt
TARGET_SCHEME := $(firstword $(subst :, ,$(TARGET_URL)))

EVAL_COMPOSE := TARGET=$(TARGET) ZAP_TARGET_URL=$(ZAP_TARGET_URL) \
	ZAP_SPIDER_PLAN=$(ZAP_SPIDER_PLAN) ZAP_SCAN_PLAN=$(ZAP_SCAN_PLAN) \
	JUICE_SHOP_PORT=$(JUICE_SHOP_PORT) DVWA_PORT=$(DVWA_PORT) BENCH_HTTP_PORT=$(BENCH_HTTP_PORT) \
	docker compose -f $(EVAL_DIR)/docker-compose.yml --profile '*'

.PHONY: start test eval-up eval-down setup-juice-shop setup-dvwa setup-wallhex-bench crawl retest zap zap-scan compare score eval


start:
	sh ./mvnw spotless:apply
	sh ./mvnw compile exec:java -Dexec.mainClass=wallhex.App -Dexec.args="--config $(WALLHEX_CONFIG)"

test:
	sh ./mvnw test

eval-up:
	$(EVAL_COMPOSE) down
	$(EVAL_COMPOSE) up -d $(TARGET_SERVICE)
	@for i in $$(seq 1 60); do curl -sf -o /dev/null $(TARGET_URL) && exit 0; sleep 2; done; echo "$(TARGET) did not start"; exit 1
	@$(MAKE) --no-print-directory setup-$(TARGET)

eval-down:
	$(EVAL_COMPOSE) down

setup-juice-shop:
	@:

setup-dvwa:
	sh $(EVAL_DIR)/scripts/dvwa-setup.sh $(TARGET_URL)

setup-wallhex-bench:
	@:

crawl: eval-up
	sh ./mvnw -q compile exec:java -Dexec.mainClass=wallhex.App -Dexec.args="--config $(CRAWL_CONFIG)"
	$(EVAL_COMPOSE) down

retest: eval-up
	@test -f $(WALLHEX_REQUESTS) || { echo "Missing $(WALLHEX_REQUESTS), run: make crawl TARGET=$(TARGET)"; exit 1; }
	sh ./mvnw -q compile exec:java -Dexec.mainClass=wallhex.App -Dexec.args="--config $(TEST_CONFIG)"
	$(EVAL_COMPOSE) down

zap: eval-up
	mkdir -p $(ZAP_DIR)
	$(EVAL_COMPOSE) run --rm zap-client-spider
	$(EVAL_COMPOSE) down

zap-scan: eval-up
	@test -f $(ZAP_HAR) || { echo "Missing $(ZAP_HAR), run: make zap TARGET=$(TARGET)"; exit 1; }
	mkdir -p $(RESULTS_DIR)
	$(EVAL_COMPOSE) run --rm zap-har-scan
	$(EVAL_COMPOSE) down

compare:
	@test -f $(WALLHEX_REQUESTS) || { echo "Missing $(WALLHEX_REQUESTS), run: make crawl TARGET=$(TARGET)"; exit 1; }
	@test -f $(ZAP_HAR) || { echo "Missing $(ZAP_HAR), run: make zap TARGET=$(TARGET)"; exit 1; }
	sh ./mvnw -q compile exec:java -Dexec.mainClass=wallhex.evaluation.Compare -Dexec.args="$(WALLHEX_REQUESTS) $(ZAP_HAR) $(COMPARISON)"

score:
	@test -f $(GROUND_TRUTH) || { echo "Missing $(GROUND_TRUTH), only targets with a ground truth can be scored"; exit 1; }
	@test -f $(FINDINGS) || { echo "Missing $(FINDINGS), run: make retest TARGET=$(TARGET)"; exit 1; }
	sh ./mvnw -q compile exec:java -Dexec.mainClass=wallhex.evaluation.Score -Dexec.args="$(GROUND_TRUTH) $(FINDINGS) $(SCORE) $(TARGET_SCHEME)"

eval:
	$(MAKE) crawl
	$(MAKE) zap
	$(MAKE) compare
