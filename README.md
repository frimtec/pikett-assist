# PAssist

![Icon](app/src/main/res/mipmap-hdpi/ic_launcher.png)
[![License][license-shield]][license]

[![Reproducible Build][reproducible-shield]][izzy-on-droid]

![Project Maintenance][maintenance-shield]
[![Code Coverage][codecov-shield]][codecov]

[![Build Status][build-status-shield]][build-status]
[![Deploy Status][deploy-status-shield]][deploy-status]

PAssist is an Android application to assist you while doing on-call duties. The name PAssist is the
short form of Pikett-Assist ('Pikett' is the Swiss German term for on-call).

PAssist works for SMS based alerting systems.

## Flavors
PAssist is available in two flavors: `oss` and `playstore`.

### OSS flavor
Since release 3.0.0 the `oss` flavor is the default flavor. 
This flavor contains all functionality and has the best usability as it is less restricted by rules of the Google Play Store.
The `oss` flavor is used for main development and testing cycles.

<a href='https://apt.izzysoft.de/fdroid/index/apk/com.github.frimtec.android.pikettassist'><img alt='Get it on IzzyOnDroid' width='180' src='https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroid.png'/></a>

### Play store flavor
The `playstore` flavor exists for ease of installation for standard Android users. Since release 3.0.0 the functionality and usability has minor limitations compared to the `oss` flavor.
This flavor is less tested compared to the `oss` flavor.

<a href='https://play.google.com/store/apps/details?id=com.github.frimtec.android.pikettassist'><img alt='Get it on Google Play' width='180' src='https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png'/></a>

## Features

### PAssist is controlled by your calendar

PAssist activates and deactivates itself based on your calendar. All supervision features are only
running, when PAssist is activated. PAssist activates some time (configurable pre-/ post-run time)
before and keeps activated some time after the events start and stop time. This ensures you won't
miss an alert in case of a small time discrepancy between the operations center time and your phone
time.
All calendar events matching a configured title pattern are considered as on-call events.
PAssist shows you an overview with all future on-call events on the calendar tab.

![Deactivated PAssist](images/PAssist_overview_deactivated.png)
![Calendar Tab](images/PAssist_calendar.png)
![Activated PAssist](images/PAssist_overview_activated.png)

### Alarming

If an SMS is received from your configured operations center, PAssist will raise an alert.
It is playing a configured ringtone and starts a vibration pattern until you confirm it with a swipe button.
When confirmed, an acknowledgement is sent back to your operations center.
The alarm goes into the confirmed alarm state and can be finally closed when all your support activities are completed.

![On-call alarm](images/PAssist_on_call_alert.png)
![Confirmed alarm](images/PAssist_on_call_alert_open.png)

### Alarm log

PAssist creates an alarm log with the start and end time of each incident.
All SMS messages received between start and end time are attached to the alarm in the log.
On the alert log tab you see all your passed alerts in an overview. Selecting an entry shows the details of an
alert incident including current state, reaction time to confirm, duration from start to end and all
received SMS
messages.
The alert log can be exported/imported from/to the external file system.

![Alert log tab](images/PAssist_alert_log_overview.png)
![Alert details](images/PAssist_alert_log_detail.png)

### Phone signal strength

PAssist will supervise the phone signal strength and notifies you with a vibration pattern if the
signal strength
is bad or off (includes airplane mode).
This ensures that you won't stay in a dead spot without recognizing it during on-call duties.

![Low/None signal alarm](images/PAssist_low_signal_alert.png)
![Low signal state info](images/PAssist_poor_signal.png)
![None signal state info](images/PAssist_no_signal.png)

### Battery level

PAssist will supervise the battery level and notifies if it is below a configured minimum level.

### Ringtone volume

PAssist can control the ringtone volume during on-call duty with separate profiles for day and
night.

### Test alarms

If the SMS alarming system in use sends daily test alarms to verify the alarming chain from end to end, PAssist can be
configured to automatically receive and acknowledge them, without interrupting the user.
On a configured daily check time, PAssist verifies if the expected test alarms have been received. If not, PAssist will
raise an alert with a configured ringtone and starts a vibration pattern until you confirm the
missing test alarm with a
swipe button.
Test alarms can be configured for different contexts, as your alarming system may send a test alarms
for various systems
that are under supervision.

![Missing test alarm detected](images/PAssist_missing_test_alarm.png)
![Alarm for missing test alarm](images/PAssist_missing_test_alarm_alert.png)
![Details to test alarm](images/PAssist_test_alarm_details.png)

### Custom state cards

PAssist can show the state of your own systems on the overview tab. A custom state card reads a JSON
document from a REST resource (HTTPS `GET`) and shows a value, an optional second line and a traffic light.
Tapping a card opens a configured link, for example the incident in your monitoring system.

The cards are refreshed only while the overview tab is visible. They never raise an alarm or a notification and
have no influence on the SMS alarming.

Prepared cards for common services, such as public status pages, can be taken from the
[card catalog](#card-catalog) instead of setting them up from scratch.

The `+` button on the overview tab leads directly to the custom state card settings. It is hidden while the
on-call state is on.

## Installation

### App stores

PAssist can be installed from [IzzyOnDroid][izzy-on-droid] or [Google&nbsp;Play][google-play].

| Store                                                                                                                                                                                                                                            | App-Flavor | Limitations                     |
|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|------------|---------------------------------|
| <a href='https://apt.izzysoft.de/fdroid/index/apk/com.github.frimtec.android.pikettassist'><img alt='Get it on IzzyOnDroid' width='180' src='https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroid.png'/></a>                      | oss        | none                            |
| <a href='https://play.google.com/store/apps/details?id=com.github.frimtec.android.pikettassist'><img alt='Get it on Google Play' width='180' src='https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png'/></a> | playstore  | manual contact syncing required |

### Install prebuilt APK from Github release page
You can download the APK file in the oss flavor from the [Github&nbsp;release&nbsp;page][github-download]. 
To install the APK you need to allow installation from unknown sources.

### Self build

Build PAssist on your own and then install the APK via ADB to your android phone.
You can decide which flavor to use. 

### SMS permissions

In order to perform the functions of PAssist, PAssist needs to be able to receive and send SMS.
As these SMS permissions are no more granted by Google, a compatible SMS adapter is required.

Currently the only supported SMS adapter is [S2MSP][secure-sms-proxy-readme].
PAssist will guide you to install this SMS adapter.

Is [S2MSP][secure-sms-proxy-readme] a safe app?
Read the reason why the answer is yes: [Why Secure‐SMS‐Proxy (S2MSP) is Safe](https://github.com/frimtec/secure-sms-proxy/wiki/Why-Secure%E2%80%90SMS%E2%80%90Proxy-(S2MSP)-is-Safe)!

### Contact read permissions (as of Android 17)

Google restricted contact read permissions in Android 17. To keep PAssist running smoothly, the app can now operate without these permissions by utilizing the new, privacy-friendly contact picker.
Unfortunately, this change introduces some important drawbacks for PAssist:
  * Operations Center: You must re-select your operations center contact after upgrading to Android 17. Additionally, if this contact\'s details change in the future, you will need to manually re-select them so PAssist can see the updates.
  * Partner Contacts: These can no longer be automatically linked via nicknames. You will now need to manually assign each partner contact.

If you prefer automatic contact syncing (requires contact read permissions), you can use the PAssist OSS version of PAssist from outside the Play Store: 
* Install from [IzzyOnDroid][izzy-on-droid]
* Download and install APK from [Github][github-download]

## Configuration

All settings can be configured from the main settings page. 

You can also export your current configuration to a JSON file or import an external file to update your setup.
When importing, only the settings contained in the external file will be overwritten. This allows you to easily share base configurations across your entire on-call team.

![Settings](images/PAssist_settings.png)

### Main settings

#### Operations center

Defines the contact of your operations center sending alarms via SMS.
The SMS received from any phone number of this contact are supervised by PAssist.

PAssist also supports operations centers using numeric and alphanumeric short code SMS numbers.
Numeric short codes are currently only supported for the following countries:

* Australia (AU) - as of release 2.18.1 and S2MSP release 3.5.2
* Belgium (BE)
* Botswana (BW)
* Brazil (BR)
* Canada (CA)
* Chile (CL)
* Denmark (DK)
* Dominican Republic (DO)
* Finland (FI)
* France (FR)
* Germany (DE)
* Greece (GR)
* Hungary (HU)
* India (IN)
* Indonesia (ID)
* Ireland (IE)
* Italy (IT)
* Morocco (MA)
* Nepal (NP)
* Netherlands (NL)
* New Zealand (NZ)
* Nigeria (NG)
* Norway (NO)
* Panama (PA)
* Singapore (SG)
* Spain (ES)
* Sweden (SE)
* Switzerland (CH)
* Turkey (TR)
* USA (US)
* United Kingdom (GB)

Alphanumeric short codes are supported in any country.

Numeric short codes can be defined as normal phone numbers in the operations centers contact.
Ensure that no separator characters (like '-') are used.

As contacts in Android cannot contain alphanumeric short code phone numbers, they can be configured
in the contact field "Company".
If the operations centers uses several alphanumeric short code phone numbers, they can be comma
separated in the contacts "Company" field.
Any regular phone numbers stored in the contacts field "Company" will be ignored.

![Operations center contact with two alphanumeric short code SMS numbers](images/Contacts-with-alphanumeric-short-codes.png)

Be aware that confirmation replies are not possible if alphanumeric short code SMS numbers are used.

#### Acknowledgement method

Method how to acknowledge alerts received from the operations center.

| Method                | Reply channel | Details                                                                                                                   |
|-----------------------|---------------|---------------------------------------------------------------------------------------------------------------------------|
| Disabled              | -             | no reply                                                                                                                  | 
| SMS with static text  | SMS           | SMS reply with a static text                                                                                              | 
| SMS with dynamic text | SMS           | SMS reply with a dynamic text (extracted from the received SMS)                                                           | 
| Fact24 ENS+           | Internet      | [Fact24 ENS+](https://fact24.f24.com/de/produkt/fact24-ens/) WEB workflow with (fixed reply: "CONFIRMED within 5 minutes" | 

##### Confirmation reply (for method: SMS with static text)

Defines the static text to send back as the confirmation reply to your operations center.

##### Confirmation reply extraction pattern (for method: SMS with dynamic text)

[Regular expression][regular-expression] pattern with one group to extract a confirmation value from
the received SMS
that will be used as the confirmation reply and sent back to your operations center.<br>
_WARNING_: If the pattern cannot extract a value from the received SMS, no acknowledgment is sent
back to your operations center!

#### Auto confirm

New alerts are automatically confirmed if received within the defined time window after the last
alarm was received, while the app is still in a confirmed alert state.
This feature ensures you can stay focused on your current case even with recurring alerts.
If set to 0 (default), alarms are never auto confirmed.

#### SMS ignore filter

[Regular expression][regular-expression] pattern to identify SMS messages
to be ignored.
If empty, SMS filtering is disabled.<br>
_WARNING_: Be careful, if the pattern is not well designed and triggers for a real alarm, you won't be alerted!

#### Alarm ringtone

Defines the ringtone that is used to alert for on-call alarms.

#### Calendar filter

Defines one specific or all of your calendars, that should be used to look for on-call events.

#### Event filter

Defines a [Regular expression][regular-expression] pattern (case insensitive) to
match the titles of your calendar events, which should be considered for your on-call duties.

#### Extract partner contacts from events

Defines whether partner contacts are extracted from on-call duty events.

#### Extraction pattern for partner contacts

Defines a [Regular expression][regular-expression] pattern to
extract partner contacts from on-call duty events.
The partner contacts are extracted from the notes field of on-call duty events.
There can be several partner contacts in the event notes.  
The extracted partner contacts are interpreted as contact nicknames.

#### Pre- /post-run time

Time in seconds to enable/disable the on-call state before and after the calender event.
The default is 300 seconds (five minutes).

#### Supervise signal strength

Selects whether to monitor signal strength.
If the battery level drops below 10%, the polling frequency for monitoring will be reduced in favour of a longer
battery life.

#### Minimal signal strength

Defines the lowest accepted signal strength level.

#### Signal filter

Defines the amount of seconds for which the signal strength must be lower than the minimal expected
level before a low
signal alarm is raised.
With filtering you can reduce false alarms.
The filter can be set between 0 (filtering off) and 10 minutes, with a default of 30 seconds.
Be aware: With higher values, it takes longer until you are notified of a dead spot.
Even with filtering enabled, the airplane mode is detected immediately.

#### Alert with notification

Defines whether an alert for low signal strength creates a notification or not.
The phone also indicates low signal strength through a vibration pattern, regardless of this setting.

#### Supervised subscription (for Dual SIM only)

For dual SIM phones you can select the subscription for which the signal strength is supervised.

#### Supervise battery level

Defines whether the battery level is supervised or not.

#### Minimal battery level

Defines the minimal battery level in percentage (between 10% - 50%).
If the current battery level falls below this minimal level, an alert notification is created.
Independent of this minimal battery level, whenever the battery level is in the danger zone
(below 10%) the polling frequency for PAssist checks (e.g. signal strength) is lowered to minimize
the power consumption.

### Test alarm settings

#### Use test alarms

Enable or disable the test alarm feature.

#### Test alarm message pattern

[Regular expression][regular-expression] pattern to identify SMS alarm messages as test alarms (case
sensitive).<br>
_WARNING_: Be careful, if the pattern is not well designed and triggers for a real alarm, you won't be alerted!

The regular expression can define a group to extract the test context (for example the name of the
system) out of the
SMS.
As an example the following regular expression could handle test alarms from two different systems 'Helios' and 'Lunar':

`^Test alarm for system (Helios|Lunar).*`

Test alarms of each group can be supervised individually.

#### Test contexts to supervise

Defines which of the available test contexts should be supervised.

#### Check time

Defines the daily time for checking whether the test alarms have been received recently.

#### Test alarm time window

Defines the time window in which the test alarm must have been received before the check time to be
accepted.

#### Check days

Defines the weekdays on which the test alarms are checked.

#### Missing test alarm ringtone

Defines the ringtone that is used to alert for missing test alarms.

![Test alarm settings](images/PAssist_settings_test_alarm.png)

### Custom state card settings

![Custom state cards](images/PAssist_custom_state_cards.png)
![Custom state cards](images/PAssist_custom_state_cards_add.png)
![Custom state cards](images/PAssist_custom_state_cards_editor.png)
![Custom state cards](images/PAssist_custom_state_cards_catalog.png)

The list shows all cards in the order they appear on the overview tab. Up to 5 cards can be defined.
A card can be enabled or disabled with its switch. The menu of a card offers edit, duplicate, move up, move down and
delete.

In the editor, "Test" sends the request with the values currently entered and shows the HTTP status, the response and
the resulting value, second line, traffic light and link.

#### Card catalog

"From catalog" in the card list opens a catalog of prepared cards, maintained in the repository
[pikett-assist-cards](https://github.com/frimtec/pikett-assist-cards). Search by name, company, category or tag, and
filter by country and category. Tapping a card shows its description, the server the card contacts, the setup notes,
whether credentials are needed, the author and the date of the last update.

"Use template" opens the editor with the card filled in, as a new card. Nothing is saved until you save it. The setup
notes are shown at the top of the editor: adapt what they mention, for example the URL or a header value with your
token, then use "Test" and save the card. Templates never contain credentials; header values are always empty after
the import.

Cards that need a newer version of PAssist are not listed.

To share a card of your own, follow the contribution guide of the
[catalog repository](https://github.com/frimtec/pikett-assist-cards#contributing). Every card is reviewed before it
is published.

Privacy: the catalog is downloaded from GitHub only when you open it, and a template only
when you tap it. No card definition, credential or other data of yours is sent. The integrity of every template is
checked against the hash of the catalog index.

#### Card

| Setting | Description |
|---|---|
| Title | Title of the card (max. 40 characters). |
| Icon | Icon of the card. |
| Only while on-call | The card is shown only while PAssist is activated by an on-call event. |

#### REST resource

| Setting | Description |
|---|---|
| URL | Absolute `https` URL of the REST resource. Plain `http` is not supported. |
| Request headers | Up to 10 additional request headers, for example `Authorization`. |
| Timeout | Connect and read timeout in seconds (1 - 30, default 10). |
| Refresh interval | Minimal age in seconds before the card is requested again (30 - 3600, default 60). |

The response must have an HTTP status 2xx and a JSON body of at most 256 KB.
Redirects are followed to `https` targets only. The request headers are not sent to another host.

_WARNING_: Header values (for example access tokens) are stored unencrypted in the app settings and are contained in
plain text in the settings export. PAssist asks for a confirmation before such an export. Take care with whom you
share the exported file.

#### Mapping

| Setting | Description |
|---|---|
| Title path | Field path of a value shown as title instead of the configured title (optional). |
| Title format | Text template for the title, `{value}` is replaced (e.g. `Service {value}`). |
| Value path | Field path of the value shown on the card. Without a path only the traffic light is shown. |
| Value format | Text template for the value, `{value}` is replaced (e.g. `{value} open incidents`). |
| Second line path | Field path of a value shown on a second line (optional). |
| Second line format | Text template for the second line, `{value}` is replaced. |
| Rules | Up to 10 rules, evaluated in order. The first matching rule defines the traffic light. Each rule has its own field path for the value it is evaluated on. Without a path the rule uses the value path. |
| Traffic light if no rule matches | Off, green, yellow or red. |
| Traffic light on error | Off, yellow or red. Used if the request or the mapping fails. |

A field path selects a value in the JSON response:

| Path element | Selects |
|---|---|
| `name` | A member of an object. Elements are separated by `.` |
| `[n]` | An array element by its zero-based index, `[-1]` is the last element. |
| `[*]` | All elements of an array: the rest of the path is applied to each element and the values are joined to a comma separated list (e.g. `INC-1, INC-2`). Elements without a value are skipped. |
| `['name with . or space']` | A member with special characters in its name. |
| `length` | As the last element on an array: the number of elements. |

Examples: `status`, `incidents.open`, `incidents.items[0].url`, `incidents.items[*].id`, `incidents.items.length`, `['a.b'].c`.

The format templates know two placeholders:

| Placeholder | Replaced by |
|---|---|
| `{value}` | The selected value as is. |
| `{value:sentence}` | The selected value as readable text: underscores become spaces, the text is written in lower case with a capital first letter (e.g. `CLEARING_NORMAL` is shown as `Clearing normal`). |

Rules are always evaluated on the selected value as is, independent of the format.

The path must select a string, a number or a boolean. Value and second line are cut to 60 characters, the title to 40.
If the title path selects no usable value, or the card cannot be updated, the configured title is shown.

Rule operators:

| Operator | Matches if |
|---|---|
| equals / not equals | The value equals / does not equal the operand (case insensitive). |
| matches regex | The whole value matches the [regular expression][regular-expression] given as operand. Values longer than 256 characters never match. |
| <, ≤, >, ≥ | Value and operand are numbers and the comparison holds. |
| exists / does not exist | The path selects a value / no value. The operand is ignored. |

If a card cannot be updated it shows the reason (`Not reachable`, `Timeout`, `HTTP <status>`, `Invalid response`
or `No value`) and the traffic light configured for errors.

#### Link

| Setting | Description |
|---|---|
| Link path | Field path of a URL in the response that is opened when the card is tapped. |
| Link URL | Static URL, used if the link path is empty or selects no value. |

Only `http` and `https` links are opened. A card without a link is refreshed when tapped.

#### Example

Response of `https://monitoring.example.org/api/v1/summary`:

```json
{
  "status": "DEGRADED",
  "incidents": { "open": 3, "items": [ { "id": "INC-1", "url": "https://monitoring.example.org/inc/1" } ] }
}
```

| Setting | Value |
|---|---|
| Value path | `incidents.open` |
| Value format | `{value} open incidents` |
| Second line path | `incidents.items[0].id` |
| Second line format | `first: {value}` |
| Rules | `status` equals `UP`: green<br>`status` equals `DEGRADED`: yellow<br>`status` matches regex `DOWN\|OUTAGE`: red |
| Link path | `incidents.items[0].url` |

The card shows `3 open incidents` and `first: INC-1` with a yellow traffic light. A tap opens the incident `INC-1`.

### Day/night profile settings

#### Profile start times

Time when day/night profile starts.

#### Ringtone volume

Defines whether PAssist should control the ringtone volume during on-call duty or not.
The desired ringtone volumes can be defined for the day and night profile separately.
If activated, the ringtone volume is automatically restored to the former value, when on-call duty is finished.

#### Battery drain

Enable "Minimize at night" to reduce power drain at night by reducing the frequency of signal strength
monitoring checks.

![Overview](images/PAssist_settings_day_night_profile.png)

## Supported languages

Currently, the following languages are supported in PAssist:

* English
* German
* French
* Italian

Translation support for any additional language is warmly welcomed - just get in contact with me.
PAssist is using [Lokalise][lokalise] to maintain language translations.

## Open-Source and free

PAssist is Open-Source and available under Apache-2.0 license.
If you find PAssist useful and use it on a regular basis for your on-call duties, a voluntary
donation is warmly
welcome.

## Disclaimer

The use of PAssist is at your own risk. The author assumes no liability for malfunctions of the application.
Any warranty claims are excluded.

## Development

PAssist is developed with [Android Studio][android-studio] with Java 17. The current Android target
SDK is 37 (Android 17-Cinnamon Bun) and the minimum SDK is 26 (Android 8.0-Oreo).

## Used libraries

* [SlideToAct][slide-to-act]
* [preferencex-android][preferencex-android]
* [Secure-SMS-Proxy API][secure-sms-proxy-api]
* [semver4j][semver4j]
* [retrofit][retrofit]

## Devices compatibility

* [Devices compatibility][devices-compatibility]

## Feedback

Feedback, bug reports or feature requests are very welcome.
You can send an email to [frimtec@gmx.ch](mailto:frimtec@gmx.ch) or [open an issue on GitHub][issues].

## Credits
---

<a href='https://lokalise.com'><img alt='lokalise logo' width='180' src='images/lokalise_logo.png'/></a>

App language translations maintained with the great localization platform [Lokalise][lokalise].

---


* [Lokalise][lokalise]: For supporting Open-Source projects.
* [bakito][github-bakito]: For implementing dual SIM support and excellent testing support.
* [IzzySoft][github-izzysoft]: For offering PAssist on IzzyOnDroid F-Droid repository.

[maintenance-shield]: https://img.shields.io/maintenance/yes/2026.svg

[license-shield]: https://img.shields.io/github/license/frimtec/pikett-assist.svg

[license]: https://opensource.org/licenses/Apache-2.0

[codecov-shield]: https://codecov.io/gh/frimtec/pikett-assist/branch/master/graph/badge.svg?token=WT64UK4Y3I

[codecov]: https://codecov.io/gh/frimtec/pikett-assist

[build-status-shield]: https://github.com/frimtec/pikett-assist/workflows/Build/badge.svg

[build-status]: https://github.com/frimtec/pikett-assist/actions?query=workflow%3ABuild

[deploy-status-shield]: https://github.com/frimtec/pikett-assist/workflows/Deploy%20release/badge.svg

[deploy-status]: https://github.com/frimtec/pikett-assist/actions?query=workflow%3A%22Deploy+release%22

[secure-sms-proxy-readme]: https://github.com/frimtec/secure-sms-proxy/blob/master/README.md

[google-play]: https://play.google.com/store/apps/details?id=com.github.frimtec.android.pikettassist

[issues]: https://github.com/frimtec/pikett-assist/issues

[devices-compatibility]: https://github.com/frimtec/pikett-assist/wiki/Device-compatibility

[izzy-on-droid]: https://apt.izzysoft.de/fdroid/index/apk/com.github.frimtec.android.pikettassist

[github-bakito]: https://github.com/bakito

[github-izzysoft]: https://github.com/IzzySoft

[regular-expression]: https://en.wikipedia.org/wiki/Regular_expression

[android-studio]: https://developer.android.com/studio

[slide-to-act]: https://github.com/cortinico/slidetoact

[preferencex-android]: https://github.com/takisoft/preferencex-android

[secure-sms-proxy-api]: https://github.com/frimtec/secure-sms-proxy

[lokalise]: https://lokalise.com/

[semver4j]: https://github.com/vdurmont/semver4j

[retrofit]: https://github.com/square/retrofit

[reproducible-shield]: https://shields.rbtlog.dev/simple/com.github.frimtec.android.pikettassist

[github-download]: https://github.com/frimtec/pikett-assist/releases/latest
