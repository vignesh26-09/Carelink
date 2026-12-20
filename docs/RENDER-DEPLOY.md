# Deploy the CareLink demo on Render

This setup publishes one Spring Boot web service. The Docker build compiles the React application and serves it from the same URL as `/api`, so login and other browser requests do not need cross-origin configuration.

## Create the demo

1. Sign in to Render with the GitHub account that can access `vignesh26-09/Carelink`.
2. Select **New → Blueprint**, choose that repository and branch `main`.
3. Select the Blueprint file at `deploy/render.yaml`; keep the proposed `carelink-demo` service and `carelink-demo-db` database.
4. The Blueprint may prompt for development seed passwords. The `prod` profile does not use those values to create accounts. To enable owner access, set `CARELINK_MASTER_ADMIN_EMAIL` to an unused inbox you control. To show sample directory entries, set `CARELINK_DEMO_DOCTORS_ENABLED=true`.
5. To exercise registration or email sign-in, configure `GMAIL_USER` and `GMAIL_APP_PASSWORD` in the service's private runtime settings. Set `CARELINK_SIGN_IN_URL` to the actual HTTPS frontend address, including a trailing slash, and set `CORS_ALLOWED_ORIGINS` to that origin. Apply the Blueprint and check the service with the [smoke test](../deploy/sample-test-runs/README.md).

This repository's Blueprint targets a portfolio demo. It uses simulated payments and medicine fulfilment. Keep the deployment restricted to synthetic data.

## After first deployment

Set `CARELINK_DEMO_DOCTORS_ENABLED=false` to stop refreshing demo availability on startup. Existing sample profiles and slots remain in the database. See the [application guide](APPLICATION-GUIDE.md) for user workflows and schema migration order.
