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

The crawler is evaluated on [OWASP Juice Shop](https://github.com/juice-shop/juice-shop), which runs locally in
Docker, and compared with the [ZAP](https://www.zaproxy.org/) Client Spider. Everything runs on `localhost`.

| Command | What it does |
| --- | --- |
| `make eval-up` | Starts Juice Shop on `http://localhost:3001` and waits until it answers (up to 2 minutes) |
| `make eval-down` | Stops and removes the containers |
| `make crawl` | Starts Juice Shop, crawls it with Wallhex, writes `evaluation/results/wallhex-requests.json`, then stops Juice Shop |
| `make zap` | Runs the ZAP Client Spider in Docker against Juice Shop (up to 10 minutes) and writes `evaluation/zap/client-spider.har` |
| `make compare` | Compares the two result files and writes `evaluation/results/comparison.txt` |
| `make eval` | Runs `crawl`, `zap` and `compare` one after another |

To use another port, set `JUICE_SHOP_PORT`, for example `make crawl JUICE_SHOP_PORT=3010`.

`make compare` needs both result files, so run `make crawl` and `make zap` first. The `evaluation/results/`
directory is ignored by git.

### Crawling any application

Start the target application, then run the crawler with the start URL and, optionally, the output file:

```sh
./mvnw compile exec:java -Dexec.mainClass=wallhex.App -Dexec.args="http://localhost:3001 evaluation/results/wallhex-requests.json"
```

`make start` runs the same command with the default URL `http://localhost:3001`, after formatting the sources.
The crawl stays inside the host of the start URL.

### DVWA

`evaluation/docker-compose.yml` also defines DVWA under the `dvwa` profile, on `http://localhost:4280`. No `make`
target uses it yet:

```sh
docker compose -f evaluation/docker-compose.yml --profile dvwa up -d
```

## Development

```sh
make test    # runs all tests; some of them start a real Chromium
```

Git hooks are defined in `lefthook.yml`: formatting (Spotless) and Checkstyle run before each commit, and the tests
run before each push.
