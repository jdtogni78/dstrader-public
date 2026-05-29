# Exchange Holiday Data Sources - Comprehensive Report

## ✅ IMPLEMENTATION STATUS

**IMPLEMENTED**: Self-hosted Apptastic Trading Calendar API (Option 2)

**Deployed Architecture:**
```
Trading Calendar API (Docker) → FamilyFund DB → DSTrader Local Cache
```

**Test Results:**
- ✅ Successfully fetches 10-11 holidays per year from Trading Calendar
- ✅ FamilyFund syncs and stores in exchange_holidays table
- ✅ DSTrader fetches from FamilyFund API and caches locally
- ✅ All 22 unit tests passing
- ✅ End-to-end integration verified

**See**: [TRADING_CALENDAR_SETUP.md](./TRADING_CALENDAR_SETUP.md) for complete setup guide

---

## Executive Summary

This report evaluates available data sources for NYSE and other exchange holiday calendars to support the DSTrader/FamilyFund holiday sync system. We assessed 9 options across free, commercial, and self-hosted solutions.

**Quick Recommendation:**
- **Development/Testing**: Hardcoded data (Option 9)
- **Production (Free)**: Finnhub API (Option 1)
- **Production (Self-hosted)**: Trading Calendar API (Option 2) ⭐ **IMPLEMENTED**
- **Enterprise**: TradingHours.com (Option 4)

---

## Detailed Source Comparison

### Option 1: Finnhub API ⭐ RECOMMENDED FOR PRODUCTION

| Category | Details |
|----------|---------|
| **Type** | REST API (Cloud-hosted) |
| **Source** | [finnhub.io](https://finnhub.io/docs/api/market-holiday) |
| **Cost** | **FREE** (60 API calls/minute)<br>Premium: $79.99/month (300 calls/min) |
| **API Endpoint** | `https://api.finnhub.io/api/v1/calendar/market-holiday` |
| **Authentication** | API Key required (free signup) |
| **Coverage** | NYSE, NASDAQ, multiple global exchanges |
| **Data Format** | JSON |
| **Update Frequency** | Real-time |
| **Historical Data** | 1 year on free tier |
| **Future Data** | Available |
| **Libraries** | ✅ Official: [Python](https://github.com/Finnhub-Stock-API/finnhub-python), [Node.js](https://github.com/Finnhub-Stock-API/finnhub-node), [Go](https://github.com/Finnhub-Stock-API/finnhub-go)<br>Community: PHP wrappers available |
| **Rate Limits** | Free: 60/min<br>Starter: 300/min<br>Developer: 600/min |
| **SLA** | Best effort (free), 99.5% uptime (paid) |
| **Documentation** | ⭐⭐⭐⭐⭐ Excellent |

**Response Example:**
```json
{
  "data": [
    {
      "atDate": "2026-01-01",
      "eventName": "New Year's Day",
      "tradingHour": ""
    },
    {
      "atDate": "2026-01-19",
      "eventName": "Martin Luther King Jr. Day",
      "tradingHour": ""
    }
  ]
}
```

**PHP Implementation:**
```php
$response = Http::get('https://api.finnhub.io/api/v1/calendar/market-holiday', [
    'exchange' => 'NYSE',
    'token' => env('FINNHUB_API_KEY')
]);
```

**Pros:**
- ✅ Free tier is generous
- ✅ Simple API, well-documented
- ✅ Multiple exchanges supported
- ✅ No server hosting required
- ✅ Official libraries available

**Cons:**
- ❌ Requires signup and API key
- ❌ Rate limits on free tier
- ❌ External dependency

**Best For:** Production use with minimal setup, small to medium usage

---

### Option 2: Trading Calendar API (Apptastic Software) ⭐ BEST SELF-HOSTED

| Category | Details |
|----------|---------|
| **Type** | REST API (Self-hosted) |
| **Source** | [GitHub - apptastic-software/trading-calendar](https://github.com/apptastic-software/trading-calendar) |
| **Cost** | **FREE** (MIT License, open source) |
| **API Endpoint** | `http://localhost:8000/api/v1/markets?mic=XNYS` (when hosted) |
| **Authentication** | None (your own server) |
| **Coverage** | 60+ exchanges worldwide |
| **Data Format** | JSON (OpenAPI 3.1 spec) |
| **Update Frequency** | Based on your deployment schedule |
| **Historical Data** | ✅ Included in data files |
| **Future Data** | ✅ Included |
| **Libraries** | ✅ Python implementation provided<br>❌ No PHP library (REST API can be called directly) |
| **Deployment** | Docker, Python, self-managed |
| **Tech Stack** | Python 3.8+, FastAPI |
| **Documentation** | ⭐⭐⭐⭐ Good (OpenAPI, Swagger) |

**MIC Codes (ISO-10383):**
- NYSE: `XNYS`
- NASDAQ: `XNAS`
- LSE: `XLON`

**API Endpoints:**
```
GET /api/v1/markets?mic=XNYS
GET /api/v1/openapi.json
Swagger UI: /docs
ReDoc UI: /redoc
```

**Docker Deployment:**
```bash
git clone https://github.com/apptastic-software/trading-calendar.git
cd trading-calendar
docker build -t trading-calendar .
docker run -p 8000:8000 trading-calendar
```

**PHP Implementation:**
```php
$response = Http::get('http://localhost:8000/api/v1/markets', [
    'mic' => 'XNYS'
]);
```

**Pros:**
- ✅ Completely free and open source
- ✅ No API keys needed
- ✅ 60+ exchanges supported
- ✅ No rate limits (your server)
- ✅ Full control over data
- ✅ Can run offline

**Cons:**
- ❌ Requires hosting infrastructure
- ❌ Manual updates needed
- ❌ No official PHP library
- ❌ Maintenance responsibility

**Best For:** Organizations wanting full control, offline capability, or avoiding external dependencies

---

### Option 3: EODHD Financial APIs

| Category | Details |
|----------|---------|
| **Type** | REST API (Cloud-hosted) |
| **Source** | [eodhd.com](https://eodhd.com/financial-apis/exchanges-api-trading-hours-and-stock-market-holidays) |
| **Cost** | Free tier: Limited<br>All-World: $79.99/month<br>All-World Extended: $199.99/month |
| **API Endpoint** | `https://eodhd.com/api/exchange-details/{EXCHANGE}` |
| **Authentication** | API Key required |
| **Coverage** | 70+ exchanges |
| **Data Format** | JSON |
| **Update Frequency** | Daily |
| **Historical Data** | 6 months back |
| **Future Data** | 6 months forward |
| **Libraries** | ✅ Python, JavaScript examples<br>❌ No official PHP library |
| **Rate Limits** | 20 requests/sec (All-World) |
| **Documentation** | ⭐⭐⭐⭐ Good |

**Response Example:**
```json
{
  "Code": "NYSE",
  "OperatingMIC": "XNYS",
  "TradingHours": {
    "Timezone": "America/New_York",
    "Holidays": [
      {"Date": "2026-01-01", "Name": "New Year's Day", "Status": "Closed"},
      {"Date": "2026-01-19", "Name": "MLK Day", "Status": "Closed"}
    ]
  }
}
```

**Pros:**
- ✅ 6-month forward/backward window
- ✅ Multiple exchanges
- ✅ Includes trading hours data

**Cons:**
- ❌ Free tier very limited
- ❌ Paid plans can be expensive
- ❌ Rate limits

**Best For:** Users already using EODHD for other financial data

---

### Option 4: TradingHours.com 🏆 MOST COMPREHENSIVE

| Category | Details |
|----------|---------|
| **Type** | REST API (Cloud-hosted) |
| **Source** | [tradinghours.com](https://www.tradinghours.com/) |
| **Cost** | **PAID ONLY**<br>Contact for pricing (enterprise focused) |
| **API Endpoint** | `https://api.tradinghours.com/v3/markets/holidays?fin_id=us.nyse` |
| **Authentication** | API Key required |
| **Coverage** | 1,000+ markets worldwide |
| **Data Format** | JSON (standardized across all markets) |
| **Update Frequency** | Daily |
| **Historical Data** | ✅ Full historical |
| **Future Data** | ✅ Full future |
| **Libraries** | ✅ [Python](https://github.com/tradinghours/tradinghours-python)<br>❌ No PHP library |
| **Delivery Options** | Cloud API, On-premise, CSV/Excel downloads |
| **SLA** | Yes (enterprise) |
| **Documentation** | ⭐⭐⭐⭐⭐ Excellent |

**Response Example:**
```json
{
  "fin_id": "US.NYSE",
  "date": "2026-01-01",
  "name": "New Year's Day",
  "schedule": "Closed",
  "is_open": false,
  "has_settlement": false,
  "observed": false,
  "memo": null
}
```

**Features:**
- Half-day schedules (e.g., 1pm close after Thanksgiving)
- Irregular schedules
- Settlement calendar
- Currency holidays
- Early close tracking

**Pros:**
- ✅ Most comprehensive data
- ✅ 1,000+ markets
- ✅ Enterprise-grade reliability
- ✅ Tracks half-days and irregularities
- ✅ Multiple delivery options

**Cons:**
- ❌ Expensive (paid only)
- ❌ Overkill for simple use cases
- ❌ No free tier

**Best For:** Large enterprises needing comprehensive, reliable data across many markets

---

### Option 5: Polygon.io

| Category | Details |
|----------|---------|
| **Type** | REST API (Cloud-hosted) |
| **Source** | [polygon.io](https://polygon.io/docs/rest/stocks/market-operations/market-holidays) |
| **Cost** | Free tier: Limited<br>Starter: $29/month<br>Developer: $99/month<br>Advanced: $199/month |
| **API Endpoint** | `https://api.polygon.io/v1/marketstatus/upcoming` |
| **Authentication** | API Key required |
| **Coverage** | US markets (NYSE, NASDAQ) |
| **Data Format** | JSON |
| **Update Frequency** | Real-time |
| **Historical Data** | ❌ Forward-looking only |
| **Future Data** | ✅ Upcoming holidays |
| **Libraries** | ✅ Python, Node.js, Go<br>❌ No PHP library |
| **Rate Limits** | 5 calls/min (free) |
| **Documentation** | ⭐⭐⭐⭐ Good |

**Pros:**
- ✅ Good for US markets
- ✅ Part of comprehensive stock data platform

**Cons:**
- ❌ Forward-looking only (no historical)
- ❌ US markets only
- ❌ Free tier very limited

**Best For:** Users already using Polygon for market data

---

### Option 6: Financial Modeling Prep

| Category | Details |
|----------|---------|
| **Type** | REST API (Cloud-hosted) |
| **Source** | [financialmodelingprep.com](https://site.financialmodelingprep.com/developer/docs/is-the-market-open-api) |
| **Cost** | Free tier: 250 calls/day<br>Starter: $14/month (300/day)<br>Professional: $29/month (1000/day) |
| **API Endpoint** | `https://financialmodelingprep.com/api/v3/is-the-market-open` |
| **Authentication** | API Key required |
| **Coverage** | US markets + EURONEXT |
| **Data Format** | JSON |
| **Update Frequency** | Real-time |
| **Historical Data** | Limited |
| **Future Data** | ✅ Available |
| **Libraries** | ❌ No official libraries (REST can be called directly) |
| **Rate Limits** | 250/day (free) |
| **Documentation** | ⭐⭐⭐ Fair |

**Pros:**
- ✅ Inexpensive paid tiers
- ✅ Decent free tier

**Cons:**
- ❌ Limited exchange coverage
- ❌ No official libraries
- ❌ Less comprehensive than alternatives

**Best For:** Budget-conscious users with US-only needs

---

### Option 7: Tradier API

| Category | Details |
|----------|---------|
| **Type** | REST API (Cloud-hosted, Brokerage) |
| **Source** | [tradier.com](https://documentation.tradier.com/brokerage-api/markets/get-calendar) |
| **Cost** | FREE with brokerage account<br>Market Data: $10/month (without brokerage) |
| **API Endpoint** | `https://api.tradier.com/v1/markets/calendar` |
| **Authentication** | OAuth 2.0 |
| **Coverage** | US markets |
| **Data Format** | JSON/XML |
| **Update Frequency** | Real-time |
| **Historical Data** | ✅ Available |
| **Future Data** | ✅ Available |
| **Libraries** | ✅ Python examples<br>❌ No official PHP library |
| **Documentation** | ⭐⭐⭐⭐ Good |

**Response Example:**
```json
{
  "calendar": {
    "days": {
      "day": [
        {
          "date": "2026-01-01",
          "status": "closed",
          "description": "New Year's Day"
        }
      ]
    }
  }
}
```

**Pros:**
- ✅ Free with brokerage account
- ✅ Good documentation
- ✅ OAuth authentication

**Cons:**
- ❌ Requires brokerage account or subscription
- ❌ US markets only
- ❌ OAuth complexity

**Best For:** Users with Tradier brokerage accounts

---

### Option 8: pandas_market_calendars (Python Library)

| Category | Details |
|----------|---------|
| **Type** | Python Library (Local/Offline) |
| **Source** | [PyPI - pandas_market_calendars](https://pypi.org/project/pandas_market_calendars/) |
| **Cost** | **FREE** (MIT License) |
| **Usage** | Python library, no API endpoint |
| **Authentication** | None |
| **Coverage** | 50+ exchanges |
| **Data Format** | Python DataFrames |
| **Update Frequency** | Package updates |
| **Historical Data** | ✅ Extensive |
| **Future Data** | ✅ Available |
| **Libraries** | ✅ Python only |
| **Installation** | `pip install pandas_market_calendars` |
| **Documentation** | ⭐⭐⭐⭐ Good |

**Python Example:**
```python
import pandas_market_calendars as mcal

nyse = mcal.get_calendar('NYSE')
holidays = nyse.holidays().holidays

# Get 2026 holidays
holidays_2026 = holidays[holidays.year == 2026]
```

**Integration Strategy:**
Could create a Python microservice that exposes this as an API:
```python
# Flask API wrapper
from flask import Flask, jsonify
import pandas_market_calendars as mcal

app = Flask(__name__)

@app.route('/api/holidays/<exchange>/<int:year>')
def get_holidays(exchange, year):
    cal = mcal.get_calendar(exchange)
    holidays = cal.holidays().holidays
    holidays_year = holidays[holidays.year == year]
    return jsonify([{
        'date': str(h),
        'name': 'Holiday'  # Library doesn't provide names
    } for h in holidays_year])
```

**Pros:**
- ✅ Completely free
- ✅ Offline capability
- ✅ 50+ exchanges
- ✅ Well-maintained
- ✅ Python integration

**Cons:**
- ❌ Python only (requires wrapper for PHP)
- ❌ Doesn't include holiday names
- ❌ Requires Python runtime
- ❌ Manual updates needed

**Best For:** Python-based projects or as backend for custom API

---

### Option 9: Hardcoded Data ⭐ BEST FOR DEVELOPMENT

| Category | Details |
|----------|---------|
| **Type** | Static Data (Codebase) |
| **Source** | Manual entry from official sources |
| **Cost** | **FREE** |
| **Maintenance** | Manual annual updates |
| **Authentication** | None |
| **Coverage** | As needed (typically 1-3 years) |
| **Data Format** | PHP array, JSON, database |
| **Update Frequency** | Manual (annually) |
| **Historical Data** | ✅ As coded |
| **Future Data** | ✅ As coded |
| **Libraries** | N/A (native code) |
| **Reliability** | ⭐⭐⭐⭐⭐ 100% (offline) |

**2026 NYSE Holidays:**
```php
private function getHardcoded2026Holidays(): array
{
    return [
        ['exchange_code' => 'NYSE', 'holiday_date' => '2026-01-01', 'holiday_name' => "New Year's Day"],
        ['exchange_code' => 'NYSE', 'holiday_date' => '2026-01-19', 'holiday_name' => 'Martin Luther King Jr. Day'],
        ['exchange_code' => 'NYSE', 'holiday_date' => '2026-02-16', 'holiday_name' => "Presidents' Day"],
        ['exchange_code' => 'NYSE', 'holiday_date' => '2026-04-03', 'holiday_name' => 'Good Friday'],
        ['exchange_code' => 'NYSE', 'holiday_date' => '2026-05-25', 'holiday_name' => 'Memorial Day'],
        ['exchange_code' => 'NYSE', 'holiday_date' => '2026-06-19', 'holiday_name' => 'Juneteenth'],
        ['exchange_code' => 'NYSE', 'holiday_date' => '2026-07-03', 'holiday_name' => 'Independence Day (observed)'],
        ['exchange_code' => 'NYSE', 'holiday_date' => '2026-09-07', 'holiday_name' => 'Labor Day'],
        ['exchange_code' => 'NYSE', 'holiday_date' => '2026-11-26', 'holiday_name' => 'Thanksgiving'],
        ['exchange_code' => 'NYSE', 'holiday_date' => '2026-12-25', 'holiday_name' => 'Christmas'],
    ];
}
```

**Official Sources:**
- [NYSE Trading Calendar PDF](https://www.nyse.com/publicdocs/nyse/ICE_NYSE_2026_Yearly_Trading_Calendar.pdf)
- [NYSE Hours & Calendars](https://www.nyse.com/trade/hours-calendars)
- [CalendarLabs](https://www.calendarlabs.com/nyse-market-holidays-2026/)
- [GuruFocus](https://www.gurufocus.com/stock-market-holidays)

**Pros:**
- ✅ Zero cost
- ✅ 100% reliable (no API failures)
- ✅ No external dependencies
- ✅ Instant (no network calls)
- ✅ Perfect for testing

**Cons:**
- ❌ Manual annual updates required
- ❌ Not scalable to many exchanges
- ❌ Maintenance burden
- ❌ Can't sync dynamically

**Best For:** Development, testing, single-exchange scenarios with low change frequency

---

## Side-by-Side Comparison

| Option | Type | Cost | Exchanges | Libraries | Complexity | Reliability | Best For |
|--------|------|------|-----------|-----------|------------|-------------|----------|
| **Finnhub** | Cloud API | Free/Paid | Multiple | ✅ Yes | Low | High | Production (Free) |
| **Trading Calendar** | Self-hosted | Free | 60+ | ✅ Python | Medium | High | Self-hosted |
| **EODHD** | Cloud API | Paid | 70+ | ❌ No | Low | High | Existing users |
| **TradingHours.com** | Cloud API | Paid | 1000+ | ✅ Python | Low | Highest | Enterprise |
| **Polygon.io** | Cloud API | Paid | US only | ✅ Yes | Low | High | US markets |
| **FMP** | Cloud API | Cheap | US/EU | ❌ No | Low | Medium | Budget |
| **Tradier** | Cloud API | Free* | US only | ❌ No | Medium | High | Brokerage users |
| **pandas_market_calendars** | Library | Free | 50+ | ✅ Python | High | Medium | Python projects |
| **Hardcoded** | Static | Free | Custom | N/A | Lowest | Highest | Dev/Testing |

\* Free with brokerage account

---

## Implementation Recommendations

### Tier 1: Immediate (Development & Testing)
```
Use: Hardcoded data (Option 9)
Timeline: Today
Cost: $0
Effort: 30 minutes
```

**Implementation:**
```php
// HolidaySyncService.php
private function getHardcodedHolidays(string $exchange, int $year): array
{
    $data = [
        'NYSE' => [
            2026 => [/* array from Option 9 */],
            2027 => [/* add as needed */],
        ],
    ];

    return $data[$exchange][$year] ?? [];
}
```

### Tier 2: Short-term (Production - Free)
```
Use: Finnhub API (Option 1)
Timeline: 1-2 days
Cost: $0 (free tier)
Effort: 2-3 hours
```

**Implementation:**
1. Sign up at finnhub.io (5 minutes)
2. Add `FINNHUB_API_KEY` to `.env`
3. Implement `fetchFromFinnhubAPI()` method
4. Test with manual sync
5. Deploy

### Tier 3: Medium-term (Self-hosted)
```
Use: Trading Calendar API (Option 2)
Timeline: 1 week
Cost: Server costs only (~$5-10/month)
Effort: 1-2 days
```

**Implementation:**
1. Deploy via Docker
2. Configure reverse proxy
3. Implement `fetchFromTradingCalendarAPI()` method
4. Set up automatic updates
5. Monitor and maintain

### Tier 4: Enterprise (If needed)
```
Use: TradingHours.com (Option 4)
Timeline: Contact sales
Cost: Contact for quote
Effort: Integration time varies
```

---

## Risk Analysis

| Risk | Hardcoded | Finnhub | Self-hosted | TradingHours |
|------|-----------|---------|-------------|--------------|
| **API Downtime** | None | Low | Low | Very Low |
| **Rate Limiting** | None | Medium (free) | None | Low |
| **Cost Increase** | None | Low | None | Medium |
| **Data Staleness** | High | Low | Medium | Very Low |
| **Maintenance** | High | Low | Medium | Low |
| **Vendor Lock-in** | None | Medium | None | High |

---

## Cost Projections (5-year)

### Scenario: 1,000 syncs/month

| Solution | Year 1 | Year 2-5 | 5-Year Total |
|----------|--------|----------|--------------|
| **Hardcoded** | $0 | $0 | $0 |
| **Finnhub Free** | $0 | $0 | $0 |
| **Finnhub Paid** | $960 | $960/yr | $4,800 |
| **Self-hosted** | $120 | $120/yr | $600 |
| **TradingHours** | $3,000+ | $3,000+/yr | $15,000+ |

\* Assumes free tier limits not exceeded for Finnhub

---

## Final Recommendation Matrix

### For DSTrader/FamilyFund Project:

**Phase 1 (Now - Week 1):**
```
✅ Hardcoded 2026-2027 data
Purpose: Complete integration testing, verify architecture
Cost: $0
```

**Phase 2 (Week 2-4):**
```
✅ Finnhub API integration
Purpose: Production deployment with real data
Cost: $0 (free tier sufficient for current usage)
Fallback: Hardcoded data already in place
```

**Phase 3 (Optional - Month 2-3):**
```
⚠️ Self-hosted Trading Calendar
Purpose: Remove external dependency, support offline
Cost: ~$10/month
Timing: Only if Finnhub limits become an issue
```

**Phase 4 (Future - Only if needed):**
```
❌ Enterprise solution (TradingHours.com)
Timing: Only if expanding to 50+ exchanges or SLA requirements
```

---

## Appendix A: Quick Start Code

### Finnhub Implementation

```php
<?php

namespace App\Services;

use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Log;

class FinnhubHolidayService
{
    private string $apiKey;
    private string $baseUrl = 'https://api.finnhub.io/api/v1';

    public function __construct()
    {
        $this->apiKey = config('services.finnhub.api_key');
    }

    public function fetchHolidays(string $exchange, int $year): array
    {
        $response = Http::get("{$this->baseUrl}/calendar/market-holiday", [
            'exchange' => $exchange,
            'token' => $this->apiKey,
        ]);

        if (!$response->successful()) {
            throw new \Exception("Finnhub API error: " . $response->status());
        }

        $data = $response->json('data', []);
        $holidays = [];

        foreach ($data as $holiday) {
            $holidayDate = $holiday['atDate'];

            // Filter by year
            if (substr($holidayDate, 0, 4) != $year) {
                continue;
            }

            $holidays[] = [
                'exchange_code' => $exchange,
                'holiday_date' => $holidayDate,
                'holiday_name' => $holiday['eventName'],
                'source' => 'Finnhub',
            ];
        }

        return $holidays;
    }
}
```

### Configuration (config/services.php)

```php
'finnhub' => [
    'api_key' => env('FINNHUB_API_KEY'),
],
```

### Environment (.env)

```
FINNHUB_API_KEY=your_api_key_here
```

---

## Appendix B: Testing Checklist

- [ ] Test Finnhub API signup and key generation
- [ ] Test API call for NYSE 2026
- [ ] Verify data format matches expected structure
- [ ] Test rate limiting behavior (free tier)
- [ ] Test error handling (invalid exchange, network failure)
- [ ] Test fallback to hardcoded data
- [ ] Verify database storage works
- [ ] Test DSTrader API consumption
- [ ] Test local file persistence
- [ ] End-to-end integration test

---

## References

1. [Finnhub API Documentation](https://finnhub.io/docs/api/market-holiday)
2. [Trading Calendar GitHub](https://github.com/apptastic-software/trading-calendar)
3. [TradingHours.com Enterprise API](https://docs.tradinghours.com/)
4. [EODHD Exchange API](https://eodhd.com/financial-apis/exchanges-api-trading-hours-and-stock-market-holidays)
5. [Polygon Market Holidays](https://polygon.io/docs/rest/stocks/market-operations/market-holidays)
6. [NYSE Official Calendar](https://www.nyse.com/trade/hours-calendars)
7. [pandas_market_calendars](https://github.com/rsheftel/pandas_market_calendars)
8. [CalendarLabs NYSE Holidays](https://www.calendarlabs.com/nyse-market-holidays-2026/)

---

**Document Version:** 1.0
**Last Updated:** 2026-01-17
**Author:** DSTrader Integration Team
**Next Review:** When implementing production solution
