# DSTrader

## IB Setup

### Data Providers
* NYSE American, BATS, ARCA, IEX, and Regional Exchanges (Network B) - Trader Workstation
* US Securities Snapshot and Futures Value Bundle - Trader Workstation ( Waived if monthly commissions reach 30 USD )




## Done
* ~~refactor portfolio for persistence (config, daily data)~~
* ~~refactor prefetch data & skip if data unavailable~~
* ~~make x labels vertical~~
* ~~test pretend portfolio since 2013~~
* ~~create real portfolio~~
* ~~Improve csv to have accessible data for plotting~~
* ~~Add boundary lines for target~~
* ~~run multiple portfolios~~
* ~~Find earliest price~~
* ~~Add cash monthly~~
* ~~Compare to no adjustment mid cycle~~
* ~~Needs weight stock to emulate 3x~~
* ~~Build docker w new code, setup pw~~
* ~~Deploy to server~~
* ~~Schedule server~~

## Todo
    https://dstrader.monday.com/boards/1259321201/pulses/1259321261

### Proper API Handling
    Validate history requests w new function
    Make timeout & retries configurable
    Find out how Timeout works
    Handling of threads & synchronized data
    Stop main thread on IB exceptions
    Handle Data Market errors
    Reconnection strategy

### Comparisons
    Create graphs for sharing
    33% 3x vs 100% spy
    test 4 seasons (growth, no growth, inflation, deflation) 

### Productization
    Better Test Coverage
    Find data source for bitcoin

### Historical Testing
    test real portfolio since 2000 (or first date available)
    Test older data

### Low Prio Improvements 2
    Remove deviation, add risk/sensitivity per stock
    Load history to plot
    Refactor stock config (separate portfolio & config)
    Decide on fast return on SimpleWrapper errors
    MISSING VALIDATE PLOTS BY SAVING IMG
    Improve price cache to allow/detect subsets of data
