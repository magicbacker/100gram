#!/usr/bin/env bash
# Generates a syntactically valid placeholder google-services.json so the Gradle plugin is satisfied.
# FCM push will NOT work with it; provide your own via the GOOGLE_SERVICES_JSON secret for push.
set -euo pipefail
client() {
cat <<EOF
    {
      "client_info": {
        "mobilesdk_app_id": "1:000000000000:android:$2",
        "android_client_info": { "package_name": "$1" }
      },
      "oauth_client": [],
      "api_key": [ { "current_key": "AIzaSy000000000000000000000000000000000" } ],
      "services": { "appinvite_service": { "other_platform_oauth_client": [] } }
    }
EOF
}
cat <<EOF
{
  "project_info": {
    "project_number": "000000000000",
    "project_id": "hundredgram-placeholder",
    "storage_bucket": "hundredgram-placeholder.appspot.com"
  },
  "client": [
$(client org.hundredgram.android 0000000000000000),
$(client org.hundredgram.android.beta 0000000000000001)
  ],
  "configuration_version": "1"
}
EOF
