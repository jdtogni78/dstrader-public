# Manual Integration Test Guide - Holiday Sync System

## Overview
This guide walks through end-to-end manual testing of the holiday sync system across FamilyFund and DSTrader.

**Test Goal**: Verify the complete workflow from external data source → FamilyFund DB → DSTrader API → Local file → Production usage

**Estimated Time**: 15-20 minutes

---

## Prerequisites

### 1. Services Running
```bash
# Check FamilyFund is running
docker ps | grep familyfund
# Should show: familyfund container running on port 3000

# Check MariaDB is running
docker ps | grep mariadb
# Should show: db container running on port 3306

# Check FamilyFund API is accessible
curl http://localhost:3000/api/health || echo "FamilyFund not accessible"
```

### 2. Database Migrations
```bash
# Run migrations if not already done
docker exec familyfund php artisan migrate

# Verify holidays_sync_logs table exists
docker exec familyfund php artisan tinker --execute="
  echo 'Tables: ';
  print_r(DB::select('SHOW TABLES'));
"
```

### 3. Initial State
```bash
# Check if exchange_holidays.json exists in DSTrader
ls -la exchange_holidays.json

# If exists, back it up
[ -f exchange_holidays.json ] && cp exchange_holidays.json exchange_holidays.json.backup

# Clean slate for testing (optional)
[ -f exchange_holidays.json ] && rm exchange_holidays.json
```

---

## Test Phase 1: FamilyFund - Sync Holidays from External Source

### Step 1.1: Run Manual Sync Command
```bash
docker exec familyfund php artisan holidays:sync NYSE 2026
```

**Expected Output:**
```
Syncing holidays for NYSE 2026...
✓ Synced XX holidays from [source]
```

**If this fails**, check:
- Is HolidaySyncService implemented correctly?
- Are external API credentials configured?
- Network connectivity to external source?

### Step 1.2: Verify Data in Database
```bash
docker exec familyfund php artisan tinker --execute="
  \$holidays = DB::table('exchange_holidays')
    ->where('exchange_code', 'NYSE')
    ->whereYear('holiday_date', 2026)
    ->orderBy('holiday_date')
    ->get();

  echo 'Found ' . count(\$holidays) . ' holidays for NYSE 2026:\n';
  foreach(\$holidays as \$h) {
    echo \$h->holiday_date . ' - ' . \$h->holiday_name . '\n';
  }
"
```

**Expected Output:**
```
Found 10 holidays for NYSE 2026:
2026-01-01 - New Year's Day
2026-01-19 - Martin Luther King Jr. Day
2026-02-16 - Presidents' Day
...
2026-12-25 - Christmas Day
```

**Checkpoint 1**: ✅ Holidays are in FamilyFund database

---

## Test Phase 2: FamilyFund - API Access

### Step 2.1: Test API Endpoint Directly
```bash
curl -s http://localhost:3000/api/exchange_holidays/NYSE/2026 | jq '.'
```

**Expected Output:**
```json
{
  "success": true,
  "data": {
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
    ]
  }
}
```

**If this fails**, check:
- Is the route defined in routes/api.php?
- Is ExchangeHolidayAPIController working?
- Check FamilyFund logs: `docker logs familyfund --tail 50`

**Checkpoint 2**: ✅ FamilyFund API returns holiday data

---

## Test Phase 3: DSTrader - Fetch from API

### Step 3.1: Build DSTrader
```bash
cd /Users/dtogni/dev/dstrader
mvn clean package -DskipTests
```

**Expected**: Build SUCCESS

### Step 3.2: Run RefreshHolidays Utility
```bash
java -cp target/DSTrader.jar com.dotstar.dstrader.RefreshHolidays NYSE 2026 2027
```

**Expected Output:**
```
Refreshing holidays for NYSE from 2026 to 2027
Fetching holidays for 2026...
✓ Successfully refreshed NYSE 2026
Fetching holidays for 2027...
✓ Successfully refreshed NYSE 2027

Holiday refresh complete. Local file updated at: exchange_holidays.json
```

**Check logs for:**
```
[main] INFO HolidayManager - Loaded holidays from API: NYSE 2026 (10 holidays)
[main] INFO HolidayManager - Saved holidays to local file: NYSE 2026
```

**If this fails**, check:
- Is FamilyFund API accessible from DSTrader?
- Check HolidayAPIClient base URL (should be http://localhost:3000)
- Check for network/firewall issues
- Look at DSTrader logs for detailed errors

### Step 3.3: Verify Local File Created
```bash
# Check file exists
ls -la exchange_holidays.json

# View contents
cat exchange_holidays.json | jq '.NYSE."2026"' | head -20
```

**Expected Output:**
```json
{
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
```

**Checkpoint 3**: ✅ DSTrader fetched data via API and saved to local file

---

## Test Phase 4: DSTrader - Use in Production Code

### Step 4.1: Test Holiday Detection
```bash
# Create a simple test program
cat > /tmp/TestHolidayValidation.java << 'EOF'
import com.dotstar.dstrader.portfolio.utils.TradingHours;
import com.dotstar.dstrader.portfolio.exceptions.MarketIsClosedException;
import java.time.LocalDateTime;

public class TestHolidayValidation {
    public static void main(String[] args) {
        // Test known holiday: New Year's Day 2026
        LocalDateTime holiday = LocalDateTime.of(2026, 1, 1, 10, 0);

        try {
            TradingHours.validateHolidays(holiday);
            System.out.println("ERROR: Should have thrown MarketIsClosedException");
        } catch (MarketIsClosedException e) {
            System.out.println("✓ Correctly detected holiday: " + e.getMessage());
        }

        // Test regular trading day
        LocalDateTime tradingDay = LocalDateTime.of(2026, 1, 2, 10, 0);

        try {
            TradingHours.validateHolidays(tradingDay);
            System.out.println("✓ Correctly identified trading day");
        } catch (MarketIsClosedException e) {
            System.out.println("ERROR: Should not have thrown exception: " + e.getMessage());
        }
    }
}
EOF

# Compile and run
javac -cp target/classes:/path/to/TwsApi.jar /tmp/TestHolidayValidation.java
java -cp target/classes:/path/to/TwsApi.jar:/tmp TestHolidayValidation
```

**Expected Output:**
```
✓ Correctly detected holiday: Today is a holiday: New Year's Day
✓ Correctly identified trading day
```

### Step 4.2: Test via Unit Tests
```bash
mvn test -Dtest=TestHolidayManager
```

**Expected Output:**
```
Tests run: 22, Failures: 0, Errors: 0, Skipped: 0
```

**Check logs for tier usage:**
```
[main] INFO HolidayManager - Loaded holidays from local file: NYSE 2026 (10 holidays)
```

**Checkpoint 4**: ✅ DSTrader uses holiday data in production code

---

## Test Phase 5: Fallback Scenarios

### Step 5.1: Test API Fallback (API Down)
```bash
# Stop FamilyFund temporarily
docker stop familyfund

# Clear DSTrader cache (force reload)
rm -rf target/classes  # Force recompile to clear cache
mvn clean compile

# Run test - should fall back to local file
mvn test -Dtest=TestHolidayManager#testTwoTierArchitecture
```

**Expected Log Output:**
```
[main] WARN HolidayManager - Failed to load holidays from API: Connection refused
[main] INFO HolidayManager - Loaded holidays from local file: NYSE 2026 (10 holidays)
```

**Expected Result:** Test passes using local file

```bash
# Restart FamilyFund
docker start familyfund
```

**Checkpoint 5**: ✅ Fallback to local file works when API unavailable

### Step 5.2: Test Total Failure (Both Tiers Down)
```bash
# Stop FamilyFund
docker stop familyfund

# Remove local file
mv exchange_holidays.json exchange_holidays.json.saved

# Try to load holidays for a year not in resources
java -cp target/classes:... -c "
  import com.dotstar.dstrader.portfolio.utils.HolidayManager;
  import java.time.LocalDate;

  HolidayManager mgr = HolidayManager.getInstance();
  try {
    mgr.isHoliday(LocalDate.of(2028, 1, 1), \"NYSE\");
  } catch (RuntimeException e) {
    System.out.println(\"✓ Correctly threw exception: \" + e.getMessage());
  }
"
```

**Expected Output:**
```
✓ Correctly threw exception: Unable to load holidays for NYSE 2028
```

```bash
# Restore everything
docker start familyfund
mv exchange_holidays.json.saved exchange_holidays.json
```

**Checkpoint 6**: ✅ System fails gracefully when both tiers unavailable

---

## Test Phase 6: Scheduled Job Integration

### Step 6.1: Run Database Seeder
```bash
docker exec familyfund php artisan db:seed --class=HolidaySyncScheduleSeeder
```

**Expected Output:**
```
Holiday sync schedule created successfully
```

### Step 6.2: Verify Scheduled Job Created
```bash
docker exec familyfund php artisan tinker --execute="
  \$job = App\Models\ScheduledJobExt::where('entity_descr', 'holidays_sync')->first();
  echo 'Scheduled Job: ' . json_encode(\$job->toArray(), JSON_PRETTY_PRINT);
"
```

**Expected Output:**
```json
{
  "id": X,
  "schedule_id": Y,
  "entity_descr": "holidays_sync",
  "entity_id": 1,
  "start_dt": "...",
  "end_dt": "..."
}
```

### Step 6.3: Manually Trigger Scheduled Job
```bash
curl -X POST http://localhost:3000/api/schedule_jobs \
  -H "Content-Type: application/json" \
  -d '{"as_of": "2026-02-01"}' | jq '.'
```

**Expected Output:**
```json
{
  "success": true,
  "data": [
    {
      "id": X,
      "scheduled_job_id": Y,
      "exchange": "NYSE",
      "synced_at": "2026-02-01 ...",
      "records_synced": 10,
      "source": "..."
    }
  ]
}
```

### Step 6.4: Verify Log Created
```bash
docker exec familyfund php artisan tinker --execute="
  \$logs = App\Models\HolidaysSyncLog::orderBy('id', 'desc')->take(3)->get();
  foreach(\$logs as \$log) {
    echo \$log->synced_at . ' - ' . \$log->exchange . ' - ' . \$log->records_synced . ' records\n';
  }
"
```

**Expected Output:**
```
2026-02-01 ... - NYSE - 10 records
...
```

**Checkpoint 7**: ✅ Scheduled job execution and logging works

---

## Test Phase 7: End-to-End Workflow

### Step 7.1: Simulate Monthly Sync
```bash
# Month 1: Initial sync
docker exec familyfund php artisan holidays:sync NYSE 2026
java -cp target/DSTrader.jar com.dotstar.dstrader.RefreshHolidays NYSE 2026

# Verify file timestamp
stat -f "%Sm" exchange_holidays.json

# Wait a moment...
sleep 5

# Month 2: Re-sync (should update)
docker exec familyfund php artisan holidays:sync NYSE 2026
java -cp target/DSTrader.jar com.dotstar.dstrader.RefreshHolidays NYSE 2026

# Verify file was updated
stat -f "%Sm" exchange_holidays.json
```

**Expected**: File timestamp should be newer

### Step 7.2: Test Actual Trading Day Validation
```bash
# Test with real DailyRun (dry run mode)
export DSTRADER_DONT_EXECUTE_ORDERS=true
export DSTRADER_DONT_RUN_STRATEGY=true
export DSTRADER_DONT_VALIDATE_TRADING_HOURS=false  # Enable validation

# Try to run on a known holiday
java -cp target/DSTrader.jar com.dotstar.dstrader.DailyRun \
  portfolios/portfolio.json morning 7496 2026-01-01

# Should fail with: "Today is a holiday: New Year's Day"

# Try to run on a trading day
java -cp target/DSTrader.jar com.dotstar.dstrader.DailyRun \
  portfolios/portfolio.json morning 7496 2026-01-02

# Should proceed (or fail for other reasons, not holiday validation)
```

**Checkpoint 8**: ✅ Real production code uses synced holiday data

---

## Success Criteria

All checkpoints must pass:

- ✅ **Checkpoint 1**: Holidays in FamilyFund database
- ✅ **Checkpoint 2**: FamilyFund API returns data
- ✅ **Checkpoint 3**: DSTrader fetches and saves to local file
- ✅ **Checkpoint 4**: DSTrader uses data in production
- ✅ **Checkpoint 5**: API→File fallback works
- ✅ **Checkpoint 6**: Graceful failure when both tiers down
- ✅ **Checkpoint 7**: Scheduled job execution works
- ✅ **Checkpoint 8**: End-to-end production usage works

---

## Cleanup

```bash
# Restore original state if needed
[ -f exchange_holidays.json.backup ] && mv exchange_holidays.json.backup exchange_holidays.json

# Clean up test data
docker exec familyfund php artisan tinker --execute="
  App\Models\HolidaysSyncLog::where('source', 'test')->delete();
"
```

---

## Troubleshooting

### FamilyFund API Returns Empty Data
```bash
# Check DB connection
docker exec familyfund php artisan tinker --execute="DB::connection()->getPdo();"

# Check repository
docker exec familyfund php artisan tinker --execute="
  \$repo = app(App\Repositories\ExchangeHolidayRepository::class);
  var_dump(\$repo);
"
```

### DSTrader Can't Connect to API
```bash
# Check network
curl -v http://localhost:3000/api/exchange_holidays/NYSE/2026

# Check firewall
netstat -an | grep 3000

# Check DSTrader configuration
grep -r "localhost:3000" src/main/java/
```

### File Not Created
```bash
# Check write permissions
touch exchange_holidays.json && rm exchange_holidays.json

# Check Java file I/O
java -cp target/classes:... -c "
  java.nio.file.Files.writeString(
    java.nio.file.Paths.get(\"test.json\"),
    \"{}\");
  System.out.println(\"Write test: \" +
    java.nio.file.Files.exists(java.nio.file.Paths.get(\"test.json\")));
"
```

---

## Next Steps After Manual Testing

1. Document any failures or issues found
2. Create automated integration tests based on this workflow
3. Add monitoring/alerting for production
4. Set up CI/CD to run integration tests
5. Create runbook for operations team

---

## Test Log Template

Copy this template and fill in results:

```
=== Holiday Sync Manual Integration Test ===
Date: _______________
Tester: _______________
Environment: _______________

Phase 1: FamilyFund Sync
  [  ] Step 1.1: Manual sync command
  [  ] Step 1.2: Verify DB data

Phase 2: FamilyFund API
  [  ] Step 2.1: API endpoint test

Phase 3: DSTrader Fetch
  [  ] Step 3.1: Build DSTrader
  [  ] Step 3.2: Run RefreshHolidays
  [  ] Step 3.3: Verify local file

Phase 4: Production Usage
  [  ] Step 4.1: Holiday detection test
  [  ] Step 4.2: Unit tests

Phase 5: Fallback Scenarios
  [  ] Step 5.1: API fallback
  [  ] Step 5.2: Total failure

Phase 6: Scheduled Jobs
  [  ] Step 6.1: Seeder
  [  ] Step 6.2: Verify job
  [  ] Step 6.3: Trigger job
  [  ] Step 6.4: Verify log

Phase 7: End-to-End
  [  ] Step 7.1: Monthly sync simulation
  [  ] Step 7.2: Trading day validation

Issues Found:
_______________________________________________
_______________________________________________

Overall Result: [PASS / FAIL]
```
