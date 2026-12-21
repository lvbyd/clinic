---
version: 1
slug: "clinic-web-src-views-portal-index-vue"
primary_target: "clinic-web/src/views/portal/index.vue"
related_targets: []
---

# Public Portal Surface Brief

## Scope

Public portal at `/`, plus consistent login/register shell refinement. Existing patient and staff application surfaces remain unchanged.

## Mode

Persuade, pinned by the explicit brief: a public hospital front door that leads visitors to browsing or authenticated care.

## Audience

Unlogged community residents on desktop or mobile; logged-in patients and staff only pass through `/` to their role home.

## Job

Understand the real hospital offering within one viewport, browse clinical departments, doctors and health articles, then start appointment booking or authenticate.

## Proof

Hospital profile from `hospital_info`, 20 clinical departments and active doctors from the existing database, and published health articles from `hospital_announcement`. No fabricated metrics, testimonials, contact details or imagery.

## Constraints

Use the existing blue-white visual system, `hospital.webp`, science article illustrations and existing empty-state artwork. Desktop multi-column and mobile single-column layouts. Mobile navigation collapses. Elder typography rules remain intact. Login/register preserve every existing field, validation rule, API and register workflow.

## Direction contract

**THESIS:** A recognizable community hospital front door built from real departments, doctors and health knowledge; it refuses generic marketing claims and invented proof.

**OWN-WORLD:** The incumbent blue-white medical interface: deep hospital blue, white surfaces, pale blue tinted dividers, restrained orange emergency/notice accents, 12–16px card radii, one soft elevation, system Chinese typography and the existing hospital illustration.

**STORY:** The visitor first recognizes the hospital and its practical service information, scans four care shortcuts, then finds a relevant department or doctor and reads trusted health guidance before choosing login or registration.

**FIRST VIEWPORT:** A slim top navigation carries logo, hospital name, department/doctor/article/visit anchors and login/register actions. Below it, a wide blue-white hospital introduction pairs real address, phone, hours and introduction with the hospital illustration; primary appointment action and service facts remain visible without scrolling on desktop and stack cleanly on mobile.

**FORM:** Extension of the existing blue-white product surface, not a new identity. Navigation anchor order follows the brief. `seed: none (pinned)` because the brief fixes the section order, navigation, card types and incumbent visual language.

**FINISH:** "unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance"

## Open Decisions

None blocking. Doctor avatars use initials derived from real names because no portrait assets exist; department cards enter the protected booking flow after login because the data model has no department description field.
