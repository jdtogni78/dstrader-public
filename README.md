# dstrader

## Old
* ~~refactor portfolio for persistence (config, daily data)~~
* ~~refactor prefetch data & skip if data unavailable~~
* ~~make x labels vertical~~
* ~~test pretend portfolio since 2013~~
* ~~create real portfolio~~
* ~~Improve csv to have accessible data for plotting~~
* ~~Add boundary lines for target~~
run multiple portfolios

## Todo
### Improvements

    validate history req w new function
    Remove deviation, add risk/sensitivity per stock
    Print config in easy to digest format
    Make timeout & retries configurable
    Handling of threads & synchronized data

    
    Find earliest price
    Find out how Timeout works
    Compare portfolios
        non adjustment
    Add cash monthly
    Test older data

### test real portfolio since 2000 (or first date available)
    Needs weight stock to emulate 3x
    Compare to no adjustment mid cycle

## test live runs
    Setup local running env
    Setup AWS running env

## Improvements 2
    Better Test Coverage
    Load history to plot
    Find data source for bitcoin
    Reconnection strategy
    Refactor stock config (separate list-like header, deviation)
    Decide on fast return on SimpleWrapper errors

## code coverage
## MISSING VALIDATE PLOTS BY SAVING IMG