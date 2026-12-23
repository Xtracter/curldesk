# CurlDesk 0.1.2

**All the power of curl, none of the syntax.**

A lightweight native-curl HTTP client for Windows and Linux, written in Java 21.
Swing, MigLayout, FlatLaf, RSyntaxTextArea and Jackson provide the UI and response
formatting; the installed curl executable performs the network operations.

## Requirements

- JDK 21 (not just a runtime) and Maven 3.9+ to compile.
- Java 21 runtime to launch a built JAR.
- Native curl 7.76+ recommended; tested with curl 8.14.1 on Linux.
- A graphical desktop session.

Check prerequisites:

```text
java -version
javac -version
mvn -version
curl --version
```

On Windows use `curl.exe --version` in cmd or PowerShell. On Ubuntu, install the
appropriate JDK, Maven and curl packages if necessary (for example
`sudo apt install openjdk-21-jdk maven curl` where available).

## Build and run

From the repository root, on either platform:

```sh
mvn clean package
java -jar target/curldesk-0.1.2-all.jar
```

The shaded JAR includes the Java dependencies, but **not** Java or native curl.
Maven needs access to Maven Central on the first build.

Windows Command Prompt:

```bat
bin\curldesk.cmd
```

Linux:

```sh
chmod +x bin/curldesk.sh
./bin/curldesk.sh
```

The scripts look for the shaded JAR and respect JAVA_HOME. To select a different
trusted curl binary, use a JVM system property:

```sh
java -Dcurldesk.curl=/usr/bin/curl -jar target/curldesk-0.1.2-all.jar
```

Windows example (Command Prompt):

```bat
java "-Dcurldesk.curl=C:\Windows\System32\curl.exe" -jar target\curldesk-0.1.2-all.jar
```

### Select curl in Settings

Open **Settings → Curl executable…** (Ctrl+,). Choose **Use curl from PATH**
(the default) or **Use a specific executable**, then type an absolute file path
or click **Browse…**. Spaces in the path are supported; do not surround it
with command-line quotes or add arguments. On Windows choose an `.exe` file.

**Test curl** runs the selected executable with `-q --version` in the
background, displays its version and features, and times out after five
seconds. Only choose trusted executables: this test runs the selected program.
No HTTP request is made. Save validates the custom path and stores the preference
in Java's per-user Preferences store. It applies to subsequent requests and
survives application restarts. Switch back to PATH and save to reset.

Precedence: the explicit JVM property `-Dcurldesk.curl=...` overrides the
saved setting, which overrides PATH. If the JVM override is active, the dialog
shows it read-only and can test it. Remove the JVM option and restart to edit
the preference. A missing custom executable fails rather than silently switching
to another curl. Session JSON cannot change the executable preference.

### IntelliJ IDEA

Open the root `pom.xml` as a Maven project, select JDK 21, reload dependencies,
and run `se.c8soft.curldesk.CurlDesk.main`.

## Using CurlDesk

1. Choose GET, POST, PUT, PATCH, DELETE, HEAD or OPTIONS and enter a complete
   HTTP or HTTPS URL.
2. Enter headers, one per line (e.g. `Accept: application/json`).
3. In **Body**, select None, Text, or File. Select a syntax for the editor.
   For JSON, add `Content-Type: application/json` yourself. Selecting a
   highlighting mode does not silently change the request headers.
4. In **Auth**, choose None, Basic, Digest or Bearer and supply credentials.
5. In **TLS**, keep verification enabled. Optionally select a custom CA bundle,
   client certificate and client private key. See the TLS notes below.
6. In **Options**, choose a timeout (1–600 seconds). Opt into redirects if
   eligible.
7. Click **Send**. Use **Cancel** to terminate the native process.
8. Inspect formatted or raw text, headers, HTTP status, duration, download size
   or diagnostic exit code. Use **Save body** to keep the received bytes.

Example: test CorneliaWS at `http://localhost:8080/index.html`, or XIA at a
configured HTTPS endpoint. An HTTP 401/404/500 is a valid HTTP response and
does not by itself mean curl failed.

### HTTP and TLS behavior

- TLS certificate and hostname verification are enabled by default.
- Insecure HTTPS and HTTP requests containing custom headers, a body or
  authentication require confirmation.
- Custom CA bundles should normally be PEM. A PEM client certificate/key pair
  is supported when the native curl TLS backend supports it. Encrypted private
  keys, certificate passwords, PKCS#12, Windows certificate-store selection
  and mTLS interoperability are not yet tested/supported as dedicated options.
  Windows curl may use Schannel; behavior differs from OpenSSL-based curl.
- Redirects are off by default and deliberately restricted to GET/HEAD
  without custom headers, authentication, client certificate or body.
  HTTPS redirects cannot downgrade to HTTP.
- HTTP and HTTPS are the only allowed schemes. URL globbing is disabled.
- The curl environment's proxy and trust settings are inherited; CurlDesk is
  independent of Java's HTTP proxy and trust store.

## Saving a project session

Use the toolbar or the **File** menu:

- **New session** (Ctrl+N): clears the current request and detaches the current file.
- **Open session** (Ctrl+O): restores a `*.curldesk.json` file without sending a request.
- **Save session** (Ctrl+S): creates a session file, or updates the currently open file.
- **Save session as** (Ctrl+Shift+S): writes a copy under a different name.

Keep separate files for projects, for example `cornelia.curldesk.json` and
`xia.curldesk.json`. The current file name appears in the window title.

A session records the method, URL including query, ordinary headers,
body mode and syntax, optional text request body, upload file path,
authentication type and username, TLS configuration/file paths, redirect option,
and timeout. Text body saving is initially opt-in because bodies may contain sensitive
data. The save dialog remembers the selection for the current session. If omitted, the body editor opens empty; review it before sending.
Referenced files are not copied into the session. Paths may need adjustment
on another computer.

The Auth password/token field is **never** serialized. Header names containing
common credential markers (authorization, cookie, token, key, credential,
session, secret, password, signature) are conservatively omitted during save
and load. This is name-based filtering, not secret detection. URLs, other
header values, usernames, optional bodies and paths can contain secrets.
Session files are unencrypted JSON: do not share or commit them without
review. Review the destination, settings and file paths when opening a session
from elsewhere. No request is automatically executed. Re-enter secrets before
sending.

The file format has version 1, strict JSON schema validation, a 16 MiB file limit
and a 2 Mi-character text-body limit. Saves write a temporary file before replacing
the destination (atomic move where supported). Responses, logs and response
history are not serialized. Sessions are saved explicitly; no autosave.

## Security and privacy decisions

- `ProcessBuilder` executes native curl directly with a fixed argument list:
  `curl -q --config -`. No shell, no arbitrary command-line options, no implicit
  curlrc. The config is escaped and passed via stdin, including credentials.
- No automatic history, telemetry, or logging. Request settings are persisted only through
  explicit session saves; the executable location is a separate per-user preference. The password input is
  masked, never serialized, and cleared when switching sessions.
- Java and curl necessarily hold credentials in process memory; this is not a
  credential vault or a guarantee against process inspection or memory dumps.
- Request file copies, raw responses and HTTP headers are staged in a
  per-request temporary directory (POSIX restrictive permissions where
  supported, inherited Windows ACLs otherwise). Files are removed in normal
  completion and cancellation; an OS crash or forced JVM termination can leave
  temporary data. Responses may contain sensitive server data, cookies or
  reflected credentials. Saving responses is an explicit user action.
- Raw curl stderr is intentionally discarded; diagnostics show exit codes and
  generic descriptions. Nothing is written to app logs.
- The application removes SSLKEYLOGFILE from the inherited curl environment.
- Response text is displayed as source, never rendered as HTML. XML formatting
  disables DTDs and external entity/schema resolution.
- Body transfers are limited to approximately 32 MiB; response headers are
  bounded to a 1 MiB preview. There is a native max-filesize limit plus polling;
  a very fast response may briefly exceed the on-disk threshold. The text
  preview is capped at 1 MiB and binary or unsupported-encoding responses
  can be saved directly. Partial data may be available after curl errors.
- The app targets a trusted local user operating a trusted curl binary; it is
  not a multi-user server or a sandbox.

## Project structure

```text
src/main/java/se/c8soft/curldesk/
  CurlDesk.java              application entry point
  core/                      curl config, discovery, execution, cancellation
  model/                     immutable request and response records
  storage/                   versioned session model and JSON persistence
  gui/                       Swing UI and response formatting
src/test/java/               JUnit tests, including local HTTP/TLS integration
bin/                         Windows and Linux launchers
pom.xml                      Maven build and executable JAR configuration
```

## Tests

```sh
mvn test
```

Integration tests create ephemeral loopback HTTP/HTTPS servers, so no remote API
or personal credentials are required. TLS tests create an ephemeral self-signed
certificate using the JDK keytool. If native curl is absent, integration tests
are skipped; unit tests still run. See TESTING.md for the actual verification
performed for this release.

## Scope of 0.1.2

This release intentionally focuses on HTTP/HTTPS, native curl execution and
the local desktop workflow. Curl command import/export, saved collections,
history, cookies, multipart form construction, proxy UI, FTP/SFTP, full verbose
trace, dark-theme switching and native installers are future work. The native
curl executable and its TLS backend determine the supported network features.
