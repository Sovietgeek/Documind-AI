# Projects API

These routes require an authenticated workspace. Each heading identifies the Spring handler.
Paths are controller paths before any gateway rewrite.

## ProjectController.list()

`GET /api/v1/projects`

List projects available to the signed-in user.

## ProjectController.get(long)

`GET /api/v1/projects/{id}`

Read one project by ID.

## ProjectController.create(Create)

`POST /api/v1/projects`

Send a JSON object with a `name` field. A successful creation returns HTTP 201.

## ProjectController.rename(long, Rename)

`POST /api/v1/projects/{id}/rename`

Send the new `name` and the project's current `generation`.
