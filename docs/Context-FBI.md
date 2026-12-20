# <!-- gdoc_comment_begin: c1 -->**Platform Roles, Features and User Stories<!-- gdoc_comment_end: c1 -->**

## **1\. Role Model**

The platform has three main roles, organized hierarchically:

* **Visitor:** unauthenticated user with read-only access to the public area of the platform.  
* **Student:** authenticated user who, in addition to public features, can take tests, track progress, participate in leaderboards and create practice content.  
* **Administrator:** user with all the features available to a student, plus additional management, moderation, validation and monitoring permissions. When an administrator takes an official test, their score does not count toward the leaderboards.

Any public feature available to a visitor is also available to a student and an administrator, and general student features can also be used by an administrator as long as they do not interfere with leaderboard integrity.

## **2\. Platform Roles**

### **2.1. Visitor**

**Brief Description**

A visitor is an unauthenticated user who accesses the public area of the platform. Their main goal is to understand the application's content and functionality before registering. They can explore subjects, tests, leaderboards and public profiles, but cannot perform actions that require user identification or modify information.

**What They Can Do&nbsp;**

* View the home page, featured tests and a summary of the leaderboards.  
* Browse the available subjects.  
* Explore the catalog of publicly visible published tests.  
* Search and filter tests by subject.  
* View the <!-- gdoc_comment_begin: c2 -->public details<!-- gdoc_comment_end: c2 -->(Title and Year) of a test.  
* View public subject and global leaderboards.  
* View users' public profiles.  
* Register, log in and recover a forgotten password.

**What They Cannot Do**

* Start or submit tests.  
* Obtain scores or participate in leaderboards.  
* Create, edit, delete or publish tests.  
* Report content of the website.  
* View a personal results history.  
* Access other users' private data.  
* View correct answers before completing a test.  
* Access student-only or administrator-only features.

**Behavior When Attempting a Restricted Action**

If a visitor attempts an action that requires authentication, such as taking a test, creating content or reporting it, the system must inform them that an account is required and provide direct access to registration or login. After authentication, the user should return to the point from which the action was started whenever possible.

**Security Considerations**

* Restrictions must be enforced on the server, not only in the user interface.  
* Visitors must never receive private data or restricted test information.  
* <!-- gdoc_comment_begin: c3 -->Public requests <!-- gdoc_comment_end: c3 -->may be subject to *rate limiting* to reduce large-scale data extraction.

**Role Objective**

Allow users to understand the value of the platform without entry barriers and make it easy for visitors to become registered users.

### **2.2. Student**

**Brief Description**

A student is a registered user, mainly a student at the University of Lleida, who uses the platform to prepare for subjects through tests. Students have access to all public visitor features and can also take official tests, obtain scores, participate in leaderboards, review their history, earn rewards and create custom practice tests.

**Official tests** can generate competitive scores that affect leaderboards. Once a score is recorded, it remains fixed, meaning that any future changes to the exam's scoring criteria will not affect previously obtained scores.

**Custom tests** <!-- gdoc_comment_begin: c4 -->created by students themselves, who write their own questions and answer options, primarily for practice. Their scores do not contribute to the competitive scores used to rank students on the leaderboards<!-- gdoc_comment_end: c4 -->

**What They Can Do**

* Perform all public actions available to visitors.  
* Browse available subjects and tests.  
* Take official tests.  
* View their scores, correct answers and mistakes.  
* View test, subject and global leaderboards.  
* Create, publish and manage custom practice tests.&nbsp;  
* View and filter their test history.  
* Earn rewards (*badges*) and view their requirements.  
* View and update editable profile information.  
* View other users' public profiles while respecting privacy rules.  
* Report incorrect or inappropriate content and submit issues about the platform.  
* Log out.

**What They Cannot Do**

* Manually modify obtained scores.  
* Directly modify leaderboards.  
* Obtain competitive scores through custom tests.  
* Modify their results history.  
* Assign or manually modify their own rewards.  
* Access private data or detailed results belonging to other students.  
* Manage or create subjects, official tests or other administrator-only features.

**Security and Integrity Considerations**

* Official test scores must be calculated and stored automatically.  
* Test submission must require confirmation before answers are graded definitively.  
* Other users' private data and detailed results must not be accessible.  
* Students must not be able to directly manipulate actions affecting scores, history or rewards.

**Role Objective**

**<!-- gdoc_comment_begin: c5 -->**Provide a practice and self-assessment tool that allows students to prepare for subjects, analyze their progress and participate in a competitive component based on reliable results.<!-- gdoc_comment_end: c5 -->

### **2.3. Administrator**

**Brief Description**

The administrator is responsible for managing, moderating and maintaining the platform. Administrators have visitor and student features, as well as access to an administration panel from which they can manage subjects, official tests, questions, custom tests from students, issues, leaderboards and statistics.

When an administrator takes an official test for validation purposes, the system may calculate and display the result, but that score must not be included in the leaderboards. Although administrators have access to student features, <!-- gdoc_comment_begin: c6 -->their accounts are not publicly discoverable, and they cannot earn student badges<!-- gdoc_comment_end: c6 -->.

**What They Can Do**

* Perform actions available to visitors and students, except where competitive participation is restricted.  
* Access the administration panel.  
* Create, edit and delete subjects.  
* Manage subject information and associated tests.  
* Create, edit, publish, withdraw and delete official tests.  
* Save official tests as drafts.  
* Add, edit, delete and reorder questions.  
* Define possible answers, the correct answer and the score for each question.  
* Preview and take official tests for validation purposes.  
* Verify automatic grading and score calculation.  
* View and manage leaderboards when there is a<!-- gdoc_comment_begin: c7 --> justified administrative reaso<!-- gdoc_comment_end: c7 -->n.  
* <!-- gdoc_comment_begin: c8 -->Moderate tests deliberately<!-- gdoc_comment_end: c8 --> and <!-- gdoc_comment_begin: c9 -->other content <!-- gdoc_comment_end: c9 -->created by students and remove those tests in case it contains inappropriate content  
* Review reported content and submitted issues.  
* Correct content and mark issues as resolved.  
* View general, subject-level and test-level <!-- gdoc_comment_begin: c10 -->statistics<!-- gdoc_comment_end: c10 -->.  
* &nbsp;

**Administrative Behavior**

* Destructive actions or actions that may affect other users must require confirmation.  
* Official tests can be prepared as drafts and validated before publication.  
* Changes to a test that already has recorded results must be handled without creating inconsistencies.

**Role Objective**

Ensure that the platform remains reliable, consistent and secure through content management, validation of official tests, moderation, issue resolution and overall system monitoring.

### **2.4. Other Relevant Information and Domain Rules**

The following rules expand the product decisions in this specification and establish a shared reference for implementation. Confirmed project decisions include the two leaderboard types, first-attempt scores for official tests (retakes are practice), current eligibility of published official tests, noncompetitive custom tests, permanent submitted scores, self-service publication of custom tests, proactive moderation and the intended author notification after moderation withdrawal.

Specific values or workflows not stated in the original requirements—such as precise report states, attempt statuses and initial grading restrictions—are presented as proposed implementation conventions. They must be reviewed and approved by the team before AI agents treat them as final acceptance criteria. Agents must not invent incompatible alternatives or silently change the class diagram. Features marked \*future scope\* are not part of the initial release.

**&nbsp;2.4.1. Reporting Test Content and Platform Problems**

Authenticated users can submit three distinct kinds of report through the same reporting workflow and the existing \`REPORT\` entity:

\| Report target \| \`REPORT.test\_id\` \| \`REPORT.question\_id\` \| Example \|

\| \--- \| \--- \| \--- \| \--- \|

\| Entire test \| Required \| \`NULL\` \| Offensive test title, misleading description, duplicated test \|

\| Specific question \| Required \| Required \| Incorrect answer, offensive question, ambiguous wording \|

\| General platform problem \| \`NULL\` \| \`NULL\` \| Page does not load, interface error, broken platform feature \|

For a question-level report, the referenced question must belong to the referenced test. A report must not refer to a question without a test. These rules require \`test\_id\` and \`question\_id\` to be nullable in the database where appropriate; the class diagram's foreign-key notation does not by itself determine nullability.

All reports require an authenticated reporter (\`reporter\_id\`). Visitors may open a public \*Report Problem\* information page but must log in before submitting anything. The form should make the target clear, request a predefined \`reason\` and allow an explanatory \`description\`.

Predefined reasons. A report about a test or question uses one of \`INCORRECT\`, \`DUPLICATED\`, \`INAPPROPRIATE\` or \`OTHER\` (US-EST-32); a general platform problem uses one of \`BUG\`, \`ACCOUNT\` or \`OTHER\` (US-EST-33). The \`description\` is optional in both cases. A user cannot report their own custom test, only published tests can be reported, and a user can hold only one pending or in-review report per test (409 otherwise). A platform problem may also include the page where it happened (\`page\_url\`) and a screenshot (\`screenshot\`, PNG, JPEG or WebP up to 5 MB, stored like the profile avatar); at most 5 platform problems can be submitted per user and day (see [Rate-Limiting.md](Rate-Limiting.md)). The report identifier is the reference number shown to the reporter. Each reporter can follow their own reports, newest first, with date, target, reason and status (US-EST-43); when an administrator resolves or dismisses a report, only the reporter receives an in-app notification with the outcome, and the reporter is never revealed to the author of the reported test. Administrators review reports about tests and questions in a queue grouped by test, newest first within each test, showing the test, question, reason, reporter, date and status and filterable by reason and status (US-ADM-20); moving a report to \`in\_review\` shows other administrators that someone is working on it. Only administrators can open this queue, because it reveals the reporter. Platform problems have their own administrators' queue (US-ADM-29), filterable by category and status and grouped by page, newest first within each page. Each row shows the category, description, page, whether a screenshot is attached (the image is read from the report itself, as it may take several megabytes), reporter, date and status, and how many platform problems about the same page were reported within one hour before or after it, to help spot incidents; the one-hour window is a proposed convention.

Proposed status convention (requires approval): the allowed report statuses are \`pending\`, \`in\_review\`, \`resolved\` and \`dismissed\`. A new report starts as \`pending\`; administrators may review it, make corrections, withdraw content, resolve it or dismiss it with a documented reason. The permitted transitions are \`pending\` → \`in\_review\` or \`dismissed\`, and \`in\_review\` → \`resolved\` or \`dismissed\`; any other change is rejected (409) and closed reports are final. Resolving or dismissing requires a \`resolution\_comment\` (up to 500 characters, 400 otherwise), stored together with \`resolved\_by\` and \`resolved\_at\` and sent to the reporter in the outcome notification (US-ADM-28). The same lifecycle applies to content reports and platform problems. \`resolved\_by\` and \`resolved\_at\` remain \`NULL\` until the report is closed as \`resolved\` or \`dismissed\`. Users may consult the status of their own reports; only administrators may modify the resolution fields. Reporting does not by itself remove content.

**&nbsp;2.4.2. Leaderboard Types, Eligibility and Score Calculation**

There are exactly two leaderboard types in the initial release:

1. Subject leaderboard: ranks students by the combined scores of their first submitted attempts across eligible official tests associated with that subject.  
2. Global leaderboard: ranks students by the sum of their subject-leaderboard scores across all subjects.

There is no separate test-level leaderboard. A test can still display a student's personal-best score and attempt history (US-EST-35); those are personal results, not a third ranking type, and the personal best does not determine the leaderboard score.

An attempt is eligible for competitive calculation only when all of the following conditions hold: it belongs to a student rather than an administrator; it is a completed, submitted attempt of an official test; the test currently has \`status \= published\` and \`is\_public \= true\`; and the attempt was created through the regular test-taking workflow rather than administrative validation. The server sets \`counts\_for\_leaderboard\`; clients cannot set it. Custom, preview, validation, unfinished and abandoned attempts never count.

First attempt per test. If a student takes an eligible official test multiple times, their contribution from that test is the score of their first submitted attempt, not their best score and not the sum of all their attempts. Later attempts are retakes for practice (US-EST-49): the server marks them \`official\_retake\`, they are stored in the student's history and may raise their personal best (US-EST-35), but they never change any leaderboard, whatever their score. An attempt abandoned without submission does not count as the first attempt.

Subject calculation. For each eligible official test in the subject, take the score of that student's first submitted attempt, or zero if they have never completed the test, and add those values together. For example:

\| Official test \| First submitted score \|

\| \--- \| \---: \|

\| Exam 2023 \| 75 \|

\| Exam 2024 \| 90 \|

\| Exam 2025 \| 80 \|

\| Subject total \| 245 \|

Global calculation. Sum the student's current subject totals. For example, scores of 245, 180 and 120 across three subjects produce a global score of 545\. Scores are added as stored, without normalizing for test difficulty or maximum possible score. This is an intentional ranking rule, including its effect that subjects with more or higher-point official tests can contribute more to the global total.

Ranking and tie-breakers. Rank entries using the following order, applying the next criterion only when the preceding one is tied:

1. Higher total score ranks first.  
2. Fewer counted attempts ranks first. Each eligible official test contributes exactly one attempt, its first submission, so this favours the student who reached the score with fewer official tests.  
3. Lower cumulative time spent on those counted attempts ranks first.  
4. If everything remains tied, display the same rank for those students. A deterministic secondary display order, such as \`username\`, may be used without changing the shared rank.

To make the second and third criteria reproducible, calculate them \*per official test\* from the counted first attempts only. Each eligible test counts one attempt; sum those counts across the eligible tests for the subject. For elapsed time, sum the durations of those same first attempts, measured from \`started\_at\` to \`submitted\_at\`. Retakes never change the score or the tie-breakers. A leaderboard correction (US-ADM-17) recalculates the score of the first attempts only.

For global ties, aggregate both tie-breaker totals across all eligible official tests in all subjects. Leaderboard entries are calculated only for students with at least one eligible submitted attempt; a missing test contribution is worth zero, not an additional attempt. Attempts deliberately abandoned without submission do not count as submitted attempts and must not be treated as scored; safeguards against repeated abandonment can be added separately if abuse appears.

Withdrawal and republication. If an administrator withdraws an official test, it becomes ineligible immediately: its contribution, and the tie-breaker values associated with that test, are removed from affected subject and global leaderboard calculations. Attempts are not deleted, and students can still see their previously earned results in their private history. While the test is withdrawn, official or custom, its attempts are marked `withdrawn` in the history, in the attempt and in its review, and report `countsForLeaderboard=false`; the client shows the 'test withdrawn - not counting' label, which disappears on republication (US-EST-37). Students cannot open or retake the withdrawn test. Administrators see every official test with its status through `GET /tests/search/officialByStatus` (optional `status` filter, `sort=updatedAt,desc` for the last change), and the publications and withdrawals of one test, with date and administrator, through `GET /auditEntries/search/statusHistory?target=/tests/{id}` (US-ADM-14). If the same official test is later republished without replacing its identity, eligible historical attempts contribute again using their stored values. Recalculations must be automatic and consistent, rather than implemented as arbitrary edits to leaderboard ranks.

Lifetime rankings and future resets. The default rankings are lifetime rankings and do not reset periodically. An exceptional administrator-initiated reset or the display of previous active periods is \*future scope\*. The existing \`LEADERBOARD\` fields do not identify periods or retain snapshots; a genuine reset/history feature therefore requires an explicitly designed persistence strategy before activation. The interface must not offer a reset that silently discards earlier results. If such a feature is implemented later, it must show each recorded period's start and end dates and preserve historical attempts.

**&nbsp;2.4.3. Test Attempts, Submission and Automatic Grading**

Both official and custom tests can be taken and graded automatically. Only eligible official-test attempts affect the competitive rankings. The \`TEST\_ATTEMPT\` and \`ANSWER\_ATTEMPT\` records also support private progress tracking and result review for custom tests.

Proposed attempt-status convention (requires approval): for the initial release, \`TEST\_ATTEMPT.status\` has the values \`in\_progress\`, \`submitted\` and \`abandoned\`. \`started\_at\` records when the attempt begins; \`submitted\_at\` is filled only on successful submission. Submission requires confirmation. After submission, the attempt's recorded result must be immutable to ordinary users. An abandoned attempt cannot be resumed as a submitted competitive result without a separately defined resume feature.

Proposed attempt-type convention (requires approval): \`TEST\_ATTEMPT.attempt\_type\` describes the execution context, with recommended values \`regular\` and \`validation\`; the official/custom distinction is derived from the linked \`TEST.test\_type\`, not duplicated in \`attempt\_type\`. Administrative previews or validation runs use \`validation\`, cannot become competitively eligible, and may be stored separately in attempt history or excluded from student-facing analytics as appropriate.

Proposed initial grading rule (requires approval: single-choice questions). Each question has at least two answer options and exactly one correct option. A correct response earns \`QUESTION.score\`; a wrong or unanswered response earns zero, with no negative marking. \`TEST.max\_score\` is the sum of all question scores and must be updated when question scores change. The submitted attempt's \`score\` is the sum of its recorded \`ANSWER\_ATTEMPT.awarded\_score\` values; \`correct\_count \+ incorrect\_count \+ unanswered\_count\` equals the number of questions in the submitted test. A question not answered at submission is recorded with \`selected\_option\_id \= NULL\`, a zero awarded score and no actual answer timestamp. For questions that are answered, the selected option must belong to that question. The initial release supports one selected answer per question; adding multiple-selection questions would require revisiting the current answer-attempt model.

Because the model stores integer \`TEST\_ATTEMPT.score\` and \`QUESTION.score\`, initial scoring uses non-negative integer values, although \`ANSWER\_ATTEMPT.awarded\_score\` is stored in a decimal-capable field. Grading, correctness and submission timestamps must be computed on the server. Before a non-author student submits a test, the API must not reveal its correct options.

**&nbsp;2.4.4. Test Ownership, States, Visibility and Publication**

\`TEST.test\_type\` distinguishes \`official\` and \`custom\` tests. Only administrators create or maintain official tests; students can author their own custom tests. Administrators may also create custom tests for practice.

\`TEST.status\` accepts \`draft\`, \`published\` and \`withdrawn\`. This field describes the lifecycle of the test. \`TEST.is\_public\` independently describes whether a published test is visible to other users. The combination of the two fields is interpreted as follows:

\| \`status\` \| \`is\_public\` \| Meaning \|

\| \--- \| \--- \| \--- \|

\| \`draft\` \| \`false\` \| Work in progress, visible to its author and authorized administrators only \|

\| \`published\` \| \`false\` \| Private custom test; its author can use it, other students cannot browse or take it \|

\| \`published\` \| \`true\` \| Publicly visible test; authenticated users can take it and visitors can inspect public details \|

\| \`withdrawn\` \| Either \| Unavailable for new regular attempts; retained for author/admin review and historical integrity \|

Official tests must be publicly accessible when published (\`status \= published\`, \`is\_public \= true\`). A published official test with \`is\_public \= false\` is not a valid normal public-release state. Draft tests are not publicly listed regardless of any inconsistent stored visibility flag; when a test is first saved as a draft, \`is\_public\` should default to \`false\`. Withdrawal overrides the public visibility flag. Publishing an official draft (US-ADM-12) requires the publication checklist and, when no administrator has validated it (US-ADM-16), an explicit confirmation: without `confirmed=true` the request is refused with a 400 whose message is the warning. Only administrators create official tests (US-ADM-08): \`POST /tests\` with \`testType\=OFFICIAL\` requires a title, a subject and a year (400 without a year), and accepts an optional description, difficulty, tags and \`source\` (up to 200 characters, for example "Final exam, June 2025"). The source is also part of the public detail (\`?projection\=testDetail\`). The subject of an official test decides which leaderboard its results count in (US-ADM-09): it can only be changed while the test has no submitted regular attempts (409 otherwise; administrator validation, in-progress and abandoned attempts do not block it), and no test can be moved to an archived subject (409). A test with such results cannot change its type either (409), so the subject rule cannot be bypassed by turning an official test into a custom one.

Authors may save custom tests as drafts, make them private, publish them publicly and move a previously public custom test back to private visibility. Custom-test publication does not require prior administrator approval. The author chooses the visibility with `isPublic` (US-EST-38): a request that publishes a custom draft without it makes the test public. A private published test is not listed in the catalog, search, subject pages or public profile, but any logged-in user with its direct link can open and take it; switching visibility never changes stored attempts. A published custom test shows its author's public name (the username) in the catalog and search results (`?projection=catalogTest`, as `authorName`) and in its detail (US-EST-13). As a proposed minimum validation policy, it requires: a subject, title, at least one valid question, at least two options per question, exactly one correct option per question, and valid non-negative integer scores. These rules are reported as a publication checklist (US-EST-39): \`GET /tests/{id}/publicationCheck\` returns every requirement as passed or failed, each naming the question by its position in the test (for example "Question 4 has no correct answer") or the field, with a target (\`type\`, \`field\`, \`number\`, \`uri\`) the client uses to open it. A refused publication returns a 400 with the same checklist (\`code \= PUBLICATION\_VALIDATION\_FAILED\`), so errors detected only by the server look the same. Administrators moderate inappropriate content through reports or proactive review and may withdraw or hide a custom test when necessary. To monitor what students share (US-ADM-19), administrators list the published (public or private) and moderation-withdrawn custom tests, never drafts, with `GET /tests/search/customForModeration?projection=moderationTest` (title, author, subject, visibility, status, publication date and number of open reports; any test field can be used in `sort`) or, most reported first, `GET /tests/search/customForModerationByReports?projection=moderationTest`; both are administrator-only (403 otherwise), and administrators can already read the questions and answers of any test. Public access to a test never means public access to its correct answers before submission.

**&nbsp;2.4.5. Edits, Deletion and Historical Score Integrity**

When a test already has submitted attempts, previously submitted scores are preserved if an administrator changes the score assigned to a question. The updated question score changes the current test maximum and applies to new submissions, but old \`TEST\_ATTEMPT.score\` and \`ANSWER\_ATTEMPT.awarded\_score\` values are not recalculated automatically. Users are not automatically notified of such a score change. Past results remain viewable in their private history. The question-by-question review (US-EST-44) is \`GET /testAttempts/{id}/review\`, available to the attempt owner or an administrator once the attempt is submitted, with an optional \`outcome=CORRECT|INCORRECT|UNANSWERED\` filter. Each question shows its position, text, outcome, points obtained, the selected answer (null when unanswered), the correct answer and \`scored=false\` when it is worth zero points. When an attempt starts, the question and option texts are recorded together with the scores and correct options, so the review shows the version taken even if the test is edited later; attempts started before this change fall back to the current texts. A content edit (question text, type or score, answer options or the correct answer) to a test that already has submitted attempts creates a new test version, for official and custom tests alike (US-ADM-31): each attempt records the version it was taken on, its review identifies it as \`testVersion\`, and the edit response carries a notice with the new version and the number of submitted attempts it leaves unaffected. Only edits to official tests are audited, and only a change of correct answer that affects submitted results links to the leaderboard correction flow (US-ADM-17), which corrects answer keys rather than question scores; custom tests do not rank. Editing a test with no submitted attempts keeps its version.

This rule is intentionally different from regrading existing submissions. It also introduces a fairness concern: historical and new scores may be based on different point distributions. Administrative edits should therefore be clearly audited, and a material change to an official test's scoring or correct answers should normally lead to withdrawal and publication of a new test record rather than silent mutation of an active competition. Each attempt keeps a snapshot of the questions, options, scores and correct answers it was taken on, together with the test version, so past results can be reconstructed without a full question-version history table.

A test with stored attempts must not be physically deleted, because doing so could destroy results, reports or ranking evidence. Instead, withdraw or hide it while preserving its records. A test that has never been attempted may be deleted subject to referential-integrity checks. `DELETE /tests/{id}` applies this (US-EST-09): only the author or an administrator may delete (403 otherwise), and the questions and answer options are removed with the test. Deletion is refused with a 409 when the test has any attempt other than an administrator's validation attempt, whatever its type or status; validation attempts are removed with the test (US-ADM-11), and deleting an official test needs the sensitive-action confirmation and is recorded in the audit log (the message gives the number and suggests making a custom test private, or withdrawing an official one), or when it has been reported. The author of a custom test withdrawn by moderation cannot delete it (403). The confirmation dialog is the client's responsibility. A subject with associated tests must not be physically deleted until those relationships have been handled under an explicit archival or deletion policy.

**&nbsp;2.4.6. Badges and Rewards**

Administrators create and maintain badges through the \`BADGE\` entity. Each badge has a name, description, icon, numeric \`requirement\_value\`, \`requirement\_type\` and active/inactive state. A requirement identifies an objectively measurable achievement. Illustrative, not yet approved requirement types include reaching a threshold of completed official tests, obtaining perfect scores in official tests or reaching an official-score milestone. Only requirement types the system explicitly supports should be selectable; the numeric field must not be interpreted as an arbitrary code expression.

Badges are earned automatically through official-test activity only. Custom tests do not award badges in the initial release. After a qualifying official submission, the server evaluates active badges and awards each qualifying badge at most once per user, by creating a \`USER\_BADGE\` record and setting \`earned\_at\`. Neither student users nor administrators may arbitrarily edit earned rewards to manipulate achievements. Administrators may disable a badge to prevent future awards; previously earned badges are retained unless a separately authorized correction is required.

An earned badge can be shown or hidden on the public profile through \`USER\_BADGE.is\_visible\`. Its details and requirements are available for viewing even before it is earned. Withdrawal of an official test removes its competitive leaderboard contribution as described above; previously earned badges remain as historical achievements unless a specific future policy explicitly provides for revocation.

**&nbsp;2.4.7. Public Profiles and Privacy**

Each registered user has a public profile identified by their \`username\`. The username must remain visible as the public identifier used by published content and ranking entries. The user can decide which optional personal information and achievements to display publicly, subject to what the platform can securely store and enforce.

The intended public-profile fields include the username, optionally the full name and email address, publicly published custom tests, earned badges marked visible, and current subject/global ranking positions. A user's personal test-answer history, private custom tests, password hash, private contact information and administrator-only information are never exposed merely because their profile is public.

Privacy defaults: email and full name are hidden unless the user explicitly opts in; individual badges follow \`USER\_BADGE.is\_visible\`, which is true for a newly earned badge and only its owner may change (US-EST-41); a hidden badge stays listed for its owner, and when the whole profile is private no earned badge is shown to other users by any route, only to its owner and administrators; only published and public custom tests are listed. Showing an email publicly requires a clear opt-in with a warning that it becomes accessible to others. Students may not inspect other users' private attempt details.

Schema limitation: \`USER\_BADGE.is\_visible\` already persists badge visibility, but the class diagram does not include persistent profile settings for public email/full-name preferences. The UI must not claim those choices are saved until suitable server-side preference storage is defined. In the meantime, keep email and full name private. Any implementation of editable profile visibility must be enforced server-side, including API responses.

Account deletion (US-EST-48). A user deletes their own account with \`POST /account-deletions\`, confirming the current password; a wrong password returns 400 and the last active administrator cannot delete their account (409). The account row is kept, anonymized, because attempts, leaderboard entries and reports must survive (History integrity): the username becomes an internal placeholder, the email, password, full name, bio, profile picture and birth date are erased, sessions and tokens are removed so the user is logged out, and notifications and earned badges are deleted. The account can no longer log in, is excluded from user searches and public profiles, and is shown as "Deleted user" in leaderboards and as the author of its tests. Custom tests without attempts or reports are deleted; the rest are made private, as in US-EST-40. Official tests, audit entries and reports are kept. Deleting a user directly with \`DELETE /users/{id}\` is not allowed (405).

**&nbsp;2.4.8. Administrative Statistics and Monitoring**

Administrators should have a statistics dashboard with concrete, meaningful measures derived from existing entities rather than arbitrary manually maintained counters. The initial set includes: totals of users and subjects; published official and custom tests; drafts and withdrawn tests; attempted and submitted tests; unique participating students; official versus custom attempts; average, highest and lowest stored test scores; question-level counts of correct, incorrect and unanswered submissions; participation by subject and test; and counts of pending, in-review, resolved and dismissed reports.

Where applicable, dashboard filters may include subject, test, official/custom type and date range based on stored timestamps. A public statistics view must not inherit the administrator's access to private answers, email addresses or individual student histories. Administrators use aggregate metrics to detect low-quality content and technical issues, not to change scores directly.

**&nbsp;2.4.9. Moderation and Author Notifications**

Administrators may proactively review published custom tests and withdraw inappropriate, inaccurate or policy-violating content even when nobody has filed a report. Moderation withdrawal changes the existing test's \`status\` to \`withdrawn\` and blocks new regular attempts, while preserving previous submissions and reports. This is different from physically deleting the test record, which is restricted when dependent history exists.

When an administrator withdraws a student-authored custom test, the intended product behavior is to notify its author, identifying the affected test and explaining the moderation action. This is covered by US-EST-34 and US-ADM-32: when an administrator withdraws the test, the author gets an in-app notification and an email with the test title, the reason and the date (US-EST-34), sent in the same transaction as the withdrawal. The withdrawal also resolves every open report about the test (US-ADM-21): each one becomes `RESOLVED` with the moderation reason as its comment, is recorded in the audit log and its reporter receives the usual outcome notification (US-EST-43). Nothing is sent to the author if the author's account no longer exists, is suspended or is the administrator's own (US-ADM-32); the reason is stored with the test either way, it is mandatory (400 otherwise) and the notification never names who reported the test. A failure to deliver the email is logged and does not undo the withdrawal. By contrast, a scoring change to an existing question does not automatically notify students who took the test; their recorded scores remain unchanged.

Design dependency: The present diagram has no notification queue, unread state, delivery channel or moderator reason field. Test withdrawal can be implemented with existing fields, but a reliable notification with explanatory text cannot be guaranteed from \`TEST.status\` alone. Before implementing those notification stories, approve an in-app or email delivery design, define where the reason and event are stored and clarify delivery failure handling. Until then, the UI can truthfully display \`withdrawn\` on the author's test page but must not claim a notification was sent.

**&nbsp;2.4.10. Data Integrity Rules and Model Interpretation**

The class diagram is the current data-model reference. To avoid accidental contradictions between multiple implementations:

\- \`LEADERBOARD\` represents ranking entries for users, not a single leaderboard object. An entry belongs to a user and has one \`leaderboard\_type\`: \`subject\` or \`global\`. Subject entries reference \`subject\_id\` and leave \`test\_id\` null; global entries leave both \`subject\_id\` and \`test\_id\` null. Only one current entry per user and scope is permitted. Test-specific leaderboard entries are not generated in the initial release.

\- \`ANSWER\_ATTEMPT\` reaches its user through \`TEST\_ATTEMPT.user\_id\`; no direct \`ANSWER\_ATTEMPT.user\_id\` column is required.

\- One question can have multiple options, but a submitted answer selects at most one option. For a given attempt and question, at most one \`ANSWER\_ATTEMPT\` record is permitted.

\- A test must be associated with one subject and one author. An administrator's official-test submissions may be graded but must never be included in rankings.

\- An active leaderboard entry can be recalculated from authoritative, eligible stored attempts. A rank or score in \`LEADERBOARD\` is derived data and must not be hand-edited as a normal operation.

\- Server-side authorization, ownership checks, grading and field validation are mandatory; hiding a button is not sufficient security.

## **3\. General Functional Consistency Rules**

1. **Permissions:** Students inherit public visitor features. Administrators inherit those features and non-competitive student workflows, but administrative validation never earns leaderboard points.  
2. **Two test types:** Only administrators create official tests. Students and administrators can create custom practice tests. Both test types can be automatically graded; only eligible official attempts influence rankings.  
3. **Two ranking types:** Only subject and global leaderboards exist in the first release; they use each student's first eligible submitted result per official test; later retakes are practice. Score and tie-break calculations follow Section 2.4.2.  
4. **No routine resets:** Rankings are lifetime totals. Exceptional period-based resets are a future feature requiring explicit historical persistence.  
5. **Publication:** Lifecycle \`status\` and public visibility \`is\_public\` are separate concepts. Custom-test publication is self-service after validation; administrators can moderate or withdraw content.  
6. **History integrity:** Submitted results are retained if tests are modified or withdrawn. Old scores are not silently regraded. Physical deletion must not destroy attempts, answers, leaderboard evidence or reports.  
7. **Privacy:** Username is public; optional profile details require consent and persistent privacy settings. Private attempts, private tests, email (by default) and password hashes remain protected.  
8. **Badges:** Administrators define badges; the platform awards them automatically based on official-test activity. Students may control earned-badge visibility but cannot arbitrarily assign achievements.  
9. **Reports:** Only authenticated users can submit reports. Test-level, question-level and platform-level reports use the nullable identifiers and status workflow in Section 2.4.1.  
10. **Security:** Permissions, ownership, answer secrecy, grading, eligibility and state transitions are always enforced on the server.

## **4\. Implementation Dependencies and Future-Scope Decisions**

This section explicitly separates the agreed functional behavior from capabilities **not yet fully supported by the current class diagram**. AI agents must not silently fabricate tables, redefine the ranking system or declare the following features implemented without an approved design decision.

\| Item \| Current position \| Implementation requirement \|

\| \--- \| \--- \| \--- \|

\| **Operational enumerations** \| The source diagram has generic string fields for report state, attempt state and execution context. \| Approve the proposed allowed values before persisting data or generating migrations; never infer arbitrary state values. \|

\| **Initial grading constraints** \| Single-answer, non-negative integer scoring with no penalties is proposed for the first release. \| Confirm question formats, minimum option count, score rules and handling unanswered questions before enforcing them. \|

\| **Moderation notifications** \| Authors should receive a notification if moderation withdraws their custom test. \| No notifications or recorded moderation reasons exist in the provided class diagram. Agree on delivery, persistence and reason capture before fulfilling US-EST-34 / US-ADM-32. \|

\| **Profile privacy preferences** \| Users should opt in to public email/full name. \| No profile-visibility settings exist in \`USER\`; add persistent preferences or defer this functionality. Keep email/full name private until supported. \|

\| **Historical leaderboard periods / resets** \| No scheduled resets. Exception-only reset is future scope. \| To retain previous active periods and their date ranges, introduce an approved period/snapshot strategy; \`LEADERBOARD.calculated\_at\` alone is insufficient. \|

\| **Historical question versions** \| Previous numerical scores are preserved after question-score changes. \| The class diagram has no test version. Proposed extension: \`TEST.content\_version\`, \`TEST\_ATTEMPT.test\_version\` and per-attempt question/option snapshots preserve the version taken; a content edit to an attempted official or custom test creates a new version (US-ADM-31). \|

\| **Question format** \| Initial release uses one correct answer and one selected option per question. \| Multiple-selection or free-text questions need a revised response model and grading rules. \|

\| **Abandoned attempts / timing abuse** \| Only submitted attempts count in the specified tie-breakers. \| Apply rate limits and protections to deter deliberate abandonment. A separate anti-abuse policy is needed if abandoned attempts are to affect competition. \|

\| **Score normalization** \| Subject and global leaderboards use raw stored scores. \| Changing to percentages, averages or weighting requires an explicit policy change and migration/recalculation, not an agent assumption. \|

\| **Platform problem details** \| US-EST-33 and US-ADM-29 need the page URL and a screenshot of a platform problem. \| The class diagram's \`REPORT\` has no fields for them. \`page\_url\` (optional, up to 2000 characters) and \`screenshot\` (optional data URI) are added to \`REPORT\` as a proposed extension; the team must approve it or the fields must be removed. \|
\| **Report resolution comment** \| Closing a report must record why it was resolved or dismissed (US-ADM-28). \| \`resolution\_comment\` (up to 500 characters, required when closing) is added to \`REPORT\` as a proposed extension; the team must approve it or the field must be removed. \|
\| **Account deletion** \| Users can erase their personal data (US-EST-48) while results, rankings and reports survive. \| The class diagram has no deletion state. Proposed extension: \`USER.deleted\_at\` marks an anonymized account, and \`ACCOUNT\_DELETION\` is a write-only command that confirms the password. \|

**Source-of-truth order:** This document's Section 2.4 defines the business behavior; user stories describe required interactions under those rules; the class diagram defines existing stored fields and relations. When the two cannot express the same behavior, record the mismatch as a design dependency rather than silently changing either one.

&nbsp;
