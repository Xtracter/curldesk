# Verification — CurlDesk 0.1.2

Tested on 2026-12-23 in a Linux environment with OpenJDK 21.0.13.1
and native curl 8.14.1 (OpenSSL 3.5.10).

- All production and test Java files compiled with the OpenJDK 21 compiler
  module using `-source 21 -target 21`, against the requested runtime libraries.
- JUnit Platform 1.11.4: **29 tests successful, zero failed, zero skipped**.
- The previous 0.1.1 release's 23 tests all passed again; six new tests
  exercise executable selection, preferences, validation and native version checks.
- Full Maven package build has not been verified. In 0.1.0 Maven validated the
  POM but dependency resolution was blocked by the proxy. This environment lacks
  a complete JDK launcher/release metadata and Maven installation.
  No binary shaded JAR is included. Build locally with `mvn clean package`
  using a complete JDK 21 and Maven.

## Coverage

| Area | Verification |
|---|---|
| HTTP | Loopback GET/POST/PUT/HEAD, binary and UTF-8 bytes, HTTP 404 |
| Authentication | Basic, Bearer, Digest challenge/retry (test checks scheme) |
| Options | Custom headers, redirect off/on, timeout |
| HTTPS | Self-signed certificate rejected by default, accepted with custom CA or explicit insecure mode |
| Lifecycle | Cancellation while active and before starting |
| Validation | Invalid URL/header injection, unsafe redirects |
| Process invocation | Fixed arguments; secrets excluded from request/auth toString |
| Formatting | Pretty JSON/XML, XML DOCTYPE rejected, binary preview |
| Sessions | Round-trip settings, UTF-8 text, file path only, credential header filtering |
| Session safety | Rejects malformed/oversized files, unknown versions and fields, embedded URL credentials |
| Session update | Replacement with no leftover temp files |
| Curl settings | Priority (JVM override, saved path, PATH), platform default, absolute executable validation, preference save/reset in isolated test node |
| Curl version test | Native curl version, path containing spaces via Unix symlink, rejects non-curl and missing executable |

## Not verified

- Swing visual layout and manual interaction; graphical display unavailable.
  Manually test Settings → Curl executable, PATH/manual radio options,
  Browse, Test curl, Save, restart and subsequent HTTP request, plus the File menu.
- Windows runtime, Windows launch script, Windows Preferences backing store,
  Schannel and mTLS.
- Native curl versions other than Linux 8.14.1.
- Full Maven package/shaded JAR launch.
- Probe timeout and output-size boundary were implemented but not exercised
  against deliberately hung or excessively verbose executables.
- Session files on specific Windows/network file systems, and atomic replacement
  guarantees on file systems not supporting atomic moves.
- Secret filtering is conservative by header name, not detection of arbitrary
  sensitive content. Review session JSON before sharing.

## Actual JUnit console output

```text
╷
├─ JUnit Platform Suite ✔
├─ JUnit Jupiter ✔
│  ├─ ResponseFormatterTest ✔
│  │  ├─ xmlRejectDoctype() ✔
│  │  ├─ jsonPrettyPrint() ✔
│  │  ├─ xmlPrettyPrint() ✔
│  │  └─ binaryPreview() ✔
│  ├─ CurlExecutorTest ✔
│  │  ├─ authAndHead() ✔
│  │  ├─ cancellation() ✔
│  │  ├─ binaryFile() ✔
│  │  ├─ redirectsAndHttpError() ✔
│  │  ├─ tlsTrustAndInsecure() ✔
│  │  ├─ digestChallenge() ✔
│  │  ├─ postBodyAndHeaderRoundTrip() ✔
│  │  ├─ preCancelledRequest() ✔
│  │  └─ nativeTimeout() ✔
│  ├─ ValidationTest ✔
│  │  ├─ rejectOtherProtocolsAndEmbeddedCredentials() ✔
│  │  ├─ noSecretsInProcessArguments() ✔
│  │  └─ rejectHeaderInjectionAndSensitiveRedirect() ✔
│  ├─ SessionStoreTest ✔
│  │  ├─ roundTripAllRequestSettings() ✔
│  │  ├─ overwriteSession() ✔
│  │  ├─ neverPersistCredentialHeaders() ✔
│  │  ├─ fileModeSavesPathNotBytes() ✔
│  │  ├─ oversizedAndInvalidFilesRejected() ✔
│  │  ├─ rejectsEmbeddedUrlCredentialsAndBadHeaders() ✔
│  │  └─ rejectUnknownVersionAndUnexpectedFields() ✔
│  └─ CurlLocatorTest ✔
│     ├─ priorityAndPlatformDefaults() ✔
│     ├─ probesNativeCurl() ✔
│     ├─ rejectsMissingRelativeAndDirectoryPath() ✔
│     ├─ executableWithSpaces() ✔
│     ├─ probeRejectsNonCurlAndMissingExecutable() ✔
│     └─ savesAndResetsUserPreference() ✔
└─ JUnit Vintage ✔

Test run finished after 4769 ms
[         8 containers found      ]
[         0 containers skipped    ]
[         8 containers started    ]
[         0 containers aborted    ]
[         8 containers successful ]
[         0 containers failed     ]
[        29 tests found           ]
[         0 tests skipped         ]
[        29 tests started         ]
[         0 tests aborted         ]
[        29 tests successful      ]
[         0 tests failed          ]


```
