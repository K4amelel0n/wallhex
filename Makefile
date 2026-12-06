JUICE_SHOP_PORT ?= 3001
JUICE_SHOP_URL := http://localhost:$(JUICE_SHOP_PORT)
EVAL_DIR := evaluation
WALLHEX_REQUESTS := $(EVAL_DIR)/results/wallhex-requests.json
ZAP_HAR := $(EVAL_DIR)/zap/client-spider.har
EVAL_COMPOSE := JUICE_SHOP_PORT=$(JUICE_SHOP_PORT) docker compose -f $(EVAL_DIR)/docker-compose.yml

.PHONY: start test eval-up eval-down crawl zap compare eval


start:
	sh ./mvnw spotless:apply
	sh ./mvnw compile exec:java -Dexec.mainClass=wallhex.App

test:
	sh ./mvnw test

eval-up:
	$(EVAL_COMPOSE) down
	$(EVAL_COMPOSE) up -d juice-shop
	@for i in $$(seq 1 60); do curl -sf -o /dev/null $(JUICE_SHOP_URL) && exit 0; sleep 2; done; echo "Juice Shop did not start"; exit 1

eval-down:
	$(EVAL_COMPOSE) down

crawl: eval-up
	sh ./mvnw -q compile exec:java -Dexec.mainClass=wallhex.App -Dexec.args="$(JUICE_SHOP_URL) $(WALLHEX_REQUESTS)"
	$(EVAL_COMPOSE) down

zap:
	$(EVAL_COMPOSE) down
	$(EVAL_COMPOSE) run --rm zap-client-spider
	$(EVAL_COMPOSE) down

compare:
	@test -f $(WALLHEX_REQUESTS) || { echo "Missing $(WALLHEX_REQUESTS), run: make crawl"; exit 1; }
	@test -f $(ZAP_HAR) || { echo "Missing $(ZAP_HAR), run: make zap"; exit 1; }
	sh ./mvnw -q compile exec:java -Dexec.mainClass=wallhex.evaluation.Compare -Dexec.args="$(WALLHEX_REQUESTS) $(ZAP_HAR)"

eval:
	$(MAKE) crawl
	$(MAKE) zap
	$(MAKE) compare
