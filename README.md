# dstrader

## Old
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

## Todo
## test live runs
    Setup local running env
    Setup AWS running env
    Print config in easy to digest format

### Proper API Handling
    Validate history requests w new function
    Make timeout & retries configurable
    Find out how Timeout works
    Handling of threads & synchronized data
    Stop main thread on IB exceptions
    Handle Data Market errors

### Productizing
    Better Test Coverage

### Historical Testing
    test real portfolio since 2000 (or first date available)
    Test older data
    Needs weight stock to emulate 3x

## Improvements 2
    Remove deviation, add risk/sensitivity per stock
    Load history to plot
    Find data source for bitcoin
    Reconnection strategy
    Refactor stock config (separate list-like header, deviation)
    Decide on fast return on SimpleWrapper errors
    MISSING VALIDATE PLOTS BY SAVING IMG
