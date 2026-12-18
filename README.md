# IncidentLane

A local Java 21 / Spring Boot / JDBC / H2 REST demo for recording a small support incident and its audit trail. No external service is contacted.

## Run

Install JDK 21 and Maven 3.9. From this directory run `mvn verify`, then `java -jar target/incidentlane-0.1.0.jar`. The server binds to 127.0.0.1:8093 and creates a dedicated H2 file under data/. In STS import Existing Maven Projects, select JDK 21, and run IncidentLane as a Spring Boot App.

Use JSON Content-Type application/json. The demo flow uses fictional data:

1. POST /incidents with {"title":"Demo search unavailable"} returns 201 with an id and revision 0.
2. POST /incidents/{id}/acknowledge with {"revision":0,"note":"Checked demo logs"}.
3. POST /incidents/{id}/resolve with {"revision":1,"note":"Demo service restored"}.
4. GET /incidents/{id} and GET /incidents/{id}/events.

The ordered phases are OPEN, ACKNOWLEDGED and RESOLVED. A wrong phase or stale revision returns 409. Invalid input returns 400; unknown UUID returns 404. Each successful transition changes the incident and appends a history row in the same transaction. An SQL update guarded by phase and revision rejects competing writes. The event primary key prevents duplicate revision records. Duplicate POST creation is not deduplicated.

Tests use a random HTTP port and a separate in-memory H2 database. This demo has no UI, authentication, multi-tenant access, notifications, deployment, or claim of production throughput. Use synthetic data only.

## Project scope

This is an AI-assisted portfolio project for local use with sample data.
