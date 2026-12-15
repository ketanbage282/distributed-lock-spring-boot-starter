$a = "http://localhost:8081"   # instance A
$b = "http://localhost:8082"   # instance B

function Race($mode, $seat) {
    curl.exe -s -X DELETE "$a/seats/$seat" | Out-Null

    # Fire both requests at the same moment: alice on instance A, bob on instance B.
    $jobA = Start-Job -ScriptBlock { param($u) curl.exe -s -X POST $u -w '\nHTTP %{http_code}' } `
        -ArgumentList "$a/seats/$seat/$mode`?user=alice"
    $jobB = Start-Job -ScriptBlock { param($u) curl.exe -s -X POST $u -w '\nHTTP %{http_code}' } `
        -ArgumentList "$b/seats/$seat/$mode`?user=bob"

    Write-Host "alice on instance A:" -ForegroundColor Yellow
    Receive-Job $jobA -Wait -AutoRemoveJob | Out-Host
    Write-Host ""
    Write-Host "bob on instance B:" -ForegroundColor Yellow
    Receive-Job $jobB -Wait -AutoRemoveJob | Out-Host
    Write-Host ""
    Write-Host "Seat owner in Redis:" -ForegroundColor Yellow
    curl.exe -s "$a/seats/$seat"
    Write-Host ""
    Write-Host ""
}

Write-Host "=== 1. WITHOUT the lock: both users try to book seat S1 at the same time ===" -ForegroundColor Cyan
Race "book-unsafe" "S1"

Write-Host "=== 2. WITH @DistributedLock: same race on seat S2 ===" -ForegroundColor Cyan
Race "book" "S2"