# Trading Calendar API Setup Guide

## Overview

This guide walks through setting up the self-hosted Trading Calendar API for holiday synchronization.

**Architecture**:
```
┌─────────────────────────┐
│  Trading Calendar API   │  Self-hosted in Docker (port 8080)
│  (Apptastic Software)   │  60+ exchanges, MIT licensed
└────────────┬────────────┘
             │
             ↓ HTTP API call
┌─────────────────────────┐
│  FamilyFund             │  Fetches & stores in MariaDB
│  HolidaySyncService     │  Scheduled jobs trigger sync
└────────────┬────────────┘
             │
             ↓ REST API
┌─────────────────────────┐
│  DSTrader               │  Fetches & caches locally
│  HolidayAPIClient       │  Fallback to local file
└─────────────────────────┘
```

---

## Step 1: Start Trading Calendar Service

The Trading Calendar service is already configured in `docker-compose.yml`.

### Start the service

```bash
cd /Users/dtogni/dev/dstrader-docker

# Start all services (including trading-calendar)
docker compose up -d

# Or start just trading-calendar
docker compose up -d trading-calendar
```

### Verify it's running

```bash
# Check container status
docker ps | grep trading-calendar

# Expected output:
# trading-calendar   ghcr.io/apptastic-software/trading-calendar:latest   Up X minutes   0.0.0.0:8000->8080/tcp

# Test API endpoint
curl -s http://localhost:8000/api/v1/markets/XNYS | jq '.'
```

**Expected response**:
```json
{
  "mic": "XNYS",
  "name": "New York Stock Exchange",
  "timezone": "America/New_York",
  "holidays": [
    {
      "date": "2026-01-01",
      "name": "New Year's Day"
    },
    {
      "date": "2026-01-19",
      "name": "Martin Luther King Jr. Day"
    },
    ...
  ],
  "earlyCloses": [...]
}
```

---

## Step 2: Configure FamilyFund

FamilyFund is already configured to use the Trading Calendar API.

### Configuration

The Trading Calendar URL is set in `config/services.php`:

```php
'trading_calendar' => [
    'url' => env('TRADING_CALENDAR_URL', 'http://trading-calendar:8080'),
],
```

**Environment variable** (optional):
```bash
# In .env file (if you want to override default)
TRADING_CALENDAR_URL=http://trading-calendar:8080
```

### Supported Exchanges

FamilyFund maps exchange codes to MIC codes:

| Exchange Code | MIC Code | Exchange Name |
|---------------|----------|---------------|
| NYSE          | XNYS     | New York Stock Exchange |
| NASDAQ        | XNAS     | NASDAQ |
| AMEX          | XASE     | NYSE American |

To add more exchanges, update the `$micCodes` array in `HolidaySyncService.php`:

```php
$micCodes = [
    'NYSE' => 'XNYS',
    'NASDAQ' => 'XNAS',
    'AMEX' => 'XASE',
    'LSE' => 'XLON',  // London Stock Exchange
    // Add more as needed
];
```

---

## Step 3: Test End-to-End Integration

### 3.1 Test Trading Calendar API Directly

```bash
# Test NYSE
curl -s http://localhost:8000/api/v1/markets/XNYS | jq '.holidays[:3]'

# Expected: Array of 2026 holidays
[
  {
    "date": "2026-01-01",
    "name": "New Year's Day"
  },
  {
    "date": "2026-01-19",
    "name": "Martin Luther King Jr. Day"
  },
  {
    "date": "2026-02-16",
    "name": "Presidents' Day"
  }
]

# Test other exchanges
curl -s http://localhost:8000/api/v1/markets/XNAS | jq '.name'  # NASDAQ
curl -s http://localhost:8000/api/v1/markets/XLON | jq '.name'  # London
```

### 3.2 Test FamilyFund Sync

```bash
# Enter FamilyFund container
docker exec -it familyfund bash

# Run manual sync for NYSE 2026
php artisan holidays:sync NYSE 2026

# Expected output:
# Fetching holidays for NYSE 2026 from external source...
# ✓ Successfully synced 10 holidays for NYSE 2026 from trading-calendar-api
```

### 3.3 Verify Database

```bash
# Still inside familyfund container
php artisan tinker

# Run this PHP code:
>>> $holidays = DB::table('exchange_holidays')
...   ->where('exchange_code', 'NYSE')
...   ->whereYear('holiday_date', 2026)
...   ->orderBy('holiday_date')
...   ->get();
>>> echo "Found " . count($holidays) . " holidays:\n";
>>> foreach($holidays as $h) {
...   echo $h->holiday_date . " - " . $h->holiday_name . "\n";
... }

# Expected output:
# Found 10 holidays:
# 2026-01-01 - New Year's Day
# 2026-01-19 - Martin Luther King Jr. Day
# 2026-02-16 - Presidents' Day
# ...
```

### 3.4 Test FamilyFund API Endpoint

```bash
# From host machine
curl -s http://localhost:3000/api/exchange_holidays/NYSE/2026 | jq '.'

# Expected response:
{
  "holidays": {
    "2026-01-01": {
      "name": "New Year's Day",
      "early_close": null
    },
    "2026-01-19": {
      "name": "Martin Luther King Jr. Day",
      "early_close": null
    },
    ...
  }
}
```

### 3.5 Test DSTrader Fetch

```bash
cd /Users/dtogni/dev/dstrader

# Build if needed
mvn clean package -DskipTests

# Run RefreshHolidays utility
java -cp target/DSTrader.jar com.dotstar.dstrader.RefreshHolidays NYSE 2026 2027

# Expected output:
# Refreshing holidays for NYSE from 2026 to 2027
# Fetching holidays for 2026...
# ✓ Successfully refreshed NYSE 2026
# Fetching holidays for 2027...
# ✓ Successfully refreshed NYSE 2027
# Holiday refresh complete. Local file updated at: exchange_holidays.json

# Verify local file
cat exchange_holidays.json | jq '.NYSE."2026"' | head -20
```

### 3.6 Test DSTrader in Production Code

```bash
# Run unit tests
mvn test -Dtest=TestHolidayManager

# Expected: All tests pass

# Test actual holiday validation
java -cp target/classes:... com.dotstar.dstrader.DailyRun \
  portfolios/portfolio.json morning 7496 2026-01-01

# Expected: Throws MarketIsClosedException: "Today is a holiday: New Year's Day"
```

---

## Step 4: Configure Scheduled Sync

### 4.1 Run Database Migrations

```bash
docker exec familyfund php artisan migrate
```

### 4.2 Seed Holiday Sync Schedule

```bash
docker exec familyfund php artisan db:seed --class=HolidaySyncScheduleSeeder
```

This creates a monthly scheduled job (1st of every month) to sync holidays.

### 4.3 Verify Scheduled Job

```bash
docker exec familyfund php artisan tinker

>>> $job = App\Models\ScheduledJobExt::where('entity_descr', 'holidays_sync')->first();
>>> echo "Schedule: " . $job->schedule->descr . "\n";
>>> echo "Entity: " . $job->entity_descr . "\n";
>>> echo "Start: " . $job->start_dt . "\n";
>>> echo "End: " . $job->end_dt . "\n";
```

### 4.4 Test Manual Trigger

```bash
# Trigger scheduled jobs for a specific date
curl -X POST http://localhost:3000/api/schedule_jobs \
  -H "Content-Type: application/json" \
  -d '{"as_of": "2026-02-01"}' | jq '.'

# Expected response includes holidays_sync execution:
{
  "success": true,
  "data": [
    {
      "id": X,
      "scheduled_job_id": Y,
      "exchange": "NYSE",
      "synced_at": "2026-02-01...",
      "records_synced": 10,
      "source": "trading-calendar-api"
    }
  ]
}
```

---

## Step 5: Production Deployment

### 5.1 Update Docker Compose on Production Server

On your production server (10.0.0.10), ensure the trading-calendar service is added to `docker-compose.yml`:

```bash
# On production server
cd /path/to/docker-compose
vim docker-compose.yml

# Add trading-calendar service (same as shown above)

# Restart services
docker compose up -d trading-calendar
```

### 5.2 Run Migrations on Production

```bash
# On production server
docker exec familyfund php artisan migrate --force
docker exec familyfund php artisan db:seed --class=HolidaySyncScheduleSeeder
```

### 5.3 Initial Data Sync

```bash
# Sync current year and next year
docker exec familyfund php artisan holidays:sync NYSE 2026
docker exec familyfund php artisan holidays:sync NYSE 2027
```

### 5.4 Add to Cron (Optional)

If you want a backup to Laravel's scheduler:

```bash
# On production server
crontab -e

# Add this line to run daily at 2am
0 2 * * * docker exec familyfund php artisan schedule_jobs:run >> /var/log/familyfund-scheduler.log 2>&1
```

---

## Troubleshooting

### Trading Calendar API Not Responding

```bash
# Check container logs
docker logs trading-calendar

# Restart container
docker compose restart trading-calendar

# Test directly
curl http://localhost:8000/api/v1/markets/XNYS
```

### FamilyFund Can't Connect to Trading Calendar

```bash
# Check network connectivity from inside familyfund container
docker exec familyfund curl http://trading-calendar:8080/api/v1/markets/XNYS

# If this fails, check Docker network
docker network inspect dstrader-docker_default
```

### No Holidays Returned

```bash
# Check FamilyFund logs
docker logs familyfund --tail 50 | grep -i holiday

# Check Trading Calendar API response
curl -s http://localhost:8000/api/v1/markets/XNYS | jq '.holidays | length'

# Should return > 0
```

### DSTrader Can't Fetch from FamilyFund

```bash
# Check FamilyFund API is accessible
curl http://localhost:3000/api/exchange_holidays/NYSE/2026

# Check familyfund.properties has correct URL
grep familyfund.price_url familyfund.properties
```

---

## Available Exchanges

The Trading Calendar API supports 60+ exchanges. Here are some examples:

| MIC Code | Exchange Name | Country |
|----------|---------------|---------|
| XNYS | New York Stock Exchange | USA |
| XNAS | NASDAQ | USA |
| XASE | NYSE American | USA |
| XLON | London Stock Exchange | UK |
| XTSE | Toronto Stock Exchange | Canada |
| XJPX | Japan Exchange Group | Japan |
| XHKG | Hong Kong Stock Exchange | Hong Kong |
| XSHG | Shanghai Stock Exchange | China |

To see all available exchanges:

```bash
# List all markets
curl -s http://localhost:8000/api/v1/markets | jq '.[] | {mic, name}'
```

---

## Benefits of This Approach

1. **Zero External Dependencies**: No API keys, no rate limits, no internet required
2. **Low Maintenance**: Docker container runs alongside existing services
3. **Free & Open Source**: MIT licensed, no costs
4. **Complete Control**: Can customize data if needed
5. **60+ Exchanges**: Future-proof for international trading
6. **Automatic Updates**: Apptastic maintains the holiday data
7. **Resilient**: DSTrader falls back to local file if API unavailable
8. **Configurable Schedule**: Change sync frequency via scheduled_jobs system

---

## Next Steps

1. Monitor the scheduled job execution in production
2. Add more exchanges as needed (NASDAQ, AMEX, etc.)
3. Consider adding early close times to the data model
4. Set up alerts for failed sync jobs
5. Document holiday data updates process for operations team
