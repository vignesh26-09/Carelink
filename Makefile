.PHONY: dev test lint build up down

dev:
	bash deploy/scripts/start-local.sh

test:
	cd backend && ./mvnw verify
	cd frontend && npm test

lint:
	cd frontend && npm run lint && npm run typecheck

build:
	docker build -f deploy/Dockerfile -t carelink:local .

up:
	bash deploy/scripts/start-docker-app.sh

down:
	bash deploy/scripts/stop-docker-app.sh
