#!/bin/bash
# check-headers.sh - Verify OWASP ZAP security headers on the nginx-served build
# Usage: bash check-headers.sh [BASE_URL]
# Default BASE_URL: http://localhost:8080 (nginx local port)

set -e

BASE_URL="${1:-http://localhost:8080}"

echo "=== Checking security headers at $BASE_URL ==="

MISSING=0

check_header() {
    local path="$1"
    local header_name="$2"
    local expected="$3"

    local result
    result=$(curl -sI "${BASE_URL}${path}" 2>/dev/null | grep -i "^${header_name}:" || true)

    if [ -z "$result" ]; then
        echo "FAIL: $header_name missing on $path"
        MISSING=$((MISSING + 1))
        return 1
    fi

    if [ -n "$expected" ]; then
        if echo "$result" | grep -qi "$expected"; then
            echo "OK: $header_name on $path (contains '$expected')"
        else
            echo "WARN: $header_name on $path present but missing '$expected'"
            MISSING=$((MISSING + 1))
            return 1
        fi
    else
        echo "OK: $header_name on $path"
    fi
    return 0
}

# Check main page
echo ""
echo "--- Main page (/) ---"
check_header "/" "Strict-Transport-Security" "max-age=31536000; includeSubDomains"
check_header "/" "X-Content-Type-Options" "nosniff"
check_header "/" "X-Frame-Options" "DENY"
check_header "/" "Content-Security-Policy" "default-src 'self'"
check_header "/" "Content-Security-Policy" "frame-ancestors 'none'"

# Check 404
echo ""
echo "--- 404 page ---"
check_header "/nonexistent-path-12345" "Strict-Transport-Security" "max-age=31536000; includeSubDomains"
check_header "/nonexistent-path-12345" "X-Content-Type-Options" "nosniff"
check_header "/nonexistent-path-12345" "X-Frame-Options" "DENY"

# Check API route
echo ""
echo "--- API route (/api/) ---"
check_header "/api/" "Strict-Transport-Security" "max-age=31536000; includeSubDomains"
check_header "/api/" "X-Content-Type-Options" "nosniff"
check_header "/api/" "X-Frame-Options" "DENY"

# Check image route (404 image should still have headers)
echo ""
echo "--- Image 404 ---"
check_header "/images/nonexistent.png" "Strict-Transport-Security" "max-age=31536000; includeSubDomains"
check_header "/images/nonexistent.png" "X-Content-Type-Options" "nosniff"
check_header "/images/nonexistent.png" "X-Frame-Options" "DENY"

# Check CSP does NOT contain unsafe-eval
echo ""
echo "--- CSP unsafe-eval check ---"
CSP=$(curl -sI "${BASE_URL}/" 2>/dev/null | grep -i "^Content-Security-Policy:" || echo "")
if echo "$CSP" | grep -qi "unsafe-eval"; then
    echo "FAIL: CSP contains unsafe-eval (should NOT be present)"
    MISSING=$((MISSING + 1))
else
    echo "OK: CSP does not contain unsafe-eval"
fi

# Check CSP does NOT contain wildcard https: for img-src (unless documented)
echo ""
echo "--- CSP wildcard check ---"
if echo "$CSP" | grep -qi "img-src[^;]*https:[^a-z]"; then
    echo "WARN: CSP img-src contains https: wildcard (documented: admin-entered URLs)"
else
    echo "OK: CSP img-src does not contain bare https: wildcard"
fi

echo ""
if [ "$MISSING" -gt 0 ]; then
    echo "=== FAILED: $MISSING missing/incorrect headers ==="
    exit 1
else
    echo "=== PASSED: All security headers present ==="
    exit 0
fi
