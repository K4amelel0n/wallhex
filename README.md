# wallhex

A DAST scanner for web applications, written in Java with Playwright (bachelor's thesis project). The crawler
discovers an application's attack surface in a real browser: it clicks elements, fills and submits forms, and records
the HTTP requests this causes.

## Requirements

- JDK 25 (the build uses `maven.compiler.release` 25)
- Docker with the Compose plugin, for the evaluation environment
- `make` and `curl`

Maven is used through the wrapper (`./mvnw`), so it does not need to be installed. Playwright downloads Chromium
on the first run.

## Evaluation environment

The crawler is evaluated on [OWASP Juice Shop](https://github.com/juice-shop/juice-shop) and
[DVWA](https://github.com/digininja/DVWA), which run locally in Docker, and compared with the
[ZAP](https://www.zaproxy.org/) Client Spider. Everything runs on `localhost`.

Every command takes `TARGET` (`juice-shop` by default, or `dvwa`), for example `make eval TARGET=dvwa`.

| Command | What it does |
| --- | --- |
| `make eval-up` | Starts the target, waits until it answers (up to 2 minutes) and prepares it (DVWA: creates the database) |
| `make eval-down` | Stops and removes the containers |
| `make crawl` | Starts the target, crawls it with Wallhex, writes `evaluation/results/<target>/wallhex-requests.json` and `crawl-stats.json` (counters, failure causes, duration), then stops it |
| `make zap` | Starts the target, runs the ZAP Client Spider against it (up to 10 minutes) and writes `evaluation/zap/<target>/client-spider.har` and `sites-tree.yaml` |
| `make compare` | Compares the two result files and writes `evaluation/results/<target>/comparison.txt`, including a "Crawl" section from `crawl-stats.json` |
| `make eval` | Runs `crawl`, `zap` and `compare` one after another |

| Target | URL | Notes |
| --- | --- | --- |
| `juice-shop` | `http://localhost:3001` (`JUICE_SHOP_PORT`) | |
| `dvwa` | `http://localhost:4280` (`DVWA_PORT`) | Security level `low`. The database is created by `evaluation/scripts/dvwa-setup.sh`. Neither tool logs in yet, so both see only the pages available without a session |

`make compare` needs both result files, so run `make crawl` and `make zap` first. The `evaluation/results/`
directory is ignored by git.

### Adding a target

1. Add the service to `evaluation/docker-compose.yml`, under its own profile.
2. Add a block to the `ifeq` chain at the top of the `Makefile` with `TARGET_URL`, `ZAP_TARGET_URL` and
   `TARGET_SERVICE`. `ZAP_TARGET_URL` is the address inside the compose network, without a default port.
3. Add a `setup-<target>` rule (it may do nothing).

### Crawling any application

Start the target application, then run the crawler with the start URL and, optionally, the output file:

```sh
./mvnw compile exec:java -Dexec.mainClass=wallhex.App -Dexec.args="http://localhost:3001 evaluation/results/wallhex-requests.json"
```

`make start` runs the same command with the default URL `http://localhost:3001`, after formatting the sources.
The crawl stays inside the host of the start URL.

## Development

```sh
make test    # runs all tests; some of them start a real Chromium
```

Git hooks are defined in `lefthook.yml`: formatting (Spotless) and Checkstyle run before each commit, and the tests
run before each push.
