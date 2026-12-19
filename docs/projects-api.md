# Projects API

These routes require an authenticated workspace. Each heading identifies the Spring handler.
Paths are controller paths before any gateway rewrite.

## com.documind.projects.ProjectController.list()

`GET /api/v1/projects`

List projects available to the signed-in user.

## com.documind.projects.ProjectController.get(long)

`GET /api/v1/projects/{id}`

Read one project by ID.

## com.documind.projects.ProjectController.create(Create)

`POST /api/v1/projects`

Send a JSON object with a `name` field. A successful creation returns HTTP 201.

## com.documind.projects.ProjectController.rename(long, Rename)

`POST /api/v1/projects/{id}/rename`

Send the new `name` and the project's current `generation`.
