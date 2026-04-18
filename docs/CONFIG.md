# Configuration

## First start

When you first start the **Parked** app you will see a screen telling you to add some parking lots. <img src="./screenshot_01.png" style="height: 10%; max-height: 64px;" alt="Main screen on first open"/>

Tap the hamburger icon in the upper left corner, and then tap on 'Settings...". <img src="./screenshot_02.png" style="height: 10%; max-height: 64px;" alt="Hamburger menu"/>

Tap on the green '+' button to add a new organization.
<img src="./screenshot_03.png" style="height: 10%; max-height: 64px;"  alt="Settings screen"/>

Enter the link where the configureation data is stored.<img src="./screenshot_04.png" style="height: 10%; max-height: 64px;" alt="Add organization/>

Tap the 'Save' button.<img src="./screenshot_05.png" style="height: 10%; max-height: 64px;" alt="Add organization form filled out"/>

Go back to the main screen.<img src="./screenshot_09.png" style="height: 10%; max-height: 64px;" alt="Main screen showing one organization"/>

Tap on the item now showing onthe main screen.<img src="./screenshot_10.png" style="height: 10%; max-height: 64px;" alt="Main screen showing an expanded organiztion revealing individual parking lots"/>

---

## Configuration Format (`parked.conf`)

The **Parked** app uses the HOCON (Human-Optimized Config Object Notation) format for its primary configuration file, named `parked.conf`. You will need to be able to configure a folder on a website and place files in it for the **Parked** app to download. How to set upa  webserver is beyound the scope of this document, but here are config fragments for an [Apache httpd v2 VHost](./examples/apache2httpd-vhost-fragment.conf) and an [Nginx server block](./nginx-server-block-fragment.conf).

### Root Structure

#### `metadata` (Required)
| Key       | Type   | Description        |
|:----------|:-------|:-------------------|
| `version` | String | Must be `"0.1.0"`. |

#### `organization` (Required)
| Key      | Type   | Status       | Description                                                               |
|:---------|:-------|:-------------|:--------------------------------------------------------------------------|
| `name`   | String | **Required** | The display name of the organization.                                     |
| `color`  | String | **Required** | Primary theme color for the organization (Hex format, e.g., `"#00FFFF"`). |
| `logo`   | String | Optional     | Filename or URL for the organization logo.                                |
| `banner` | String | Optional     | Filename or URL for the organization banner image.                        |

#### `lots` (Required)
An array of objects representing individual parking lots.

##### Lot Object Fields
| Key            | Type   | Status       | Description                                             |
|:---------------|:-------|:-------------|:--------------------------------------------------------|
| `name`         | String | **Required** | The display name of the parking lot.                    |
| `color`        | String | **Required** | Primary theme color for this specific lot (Hex format). |
| `allowed_list` | String | **Required** | Filename or URL of the CSV containing allowed plates.   |
| `visitor_list` | String | **Required** | Filename or URL of the CSV containing visitor plates.   |
| `watched_list` | String | Optional     | Filename or URL of the CSV containing watched plates.   |
| `logo`         | String | Optional     | Filename or URL for the lot-specific logo.              |

---

### Example `parked.conf`

```hocon
metadata {
  version = "0.1.0"
}

organization {
  name = "Han Fastolfe Corp."
  banner = "hfc-banner.png"
  logo = "hfc-logo.png"
  color = "#00FFFF"
}

lots [
  {
    name = "Front Lot"
    allowed_list = "front-lot-allowed.csv"
    visitor_list = "front-lot-visitors.csv"
    watched_list = "front-lot-watched.csv"
    logo = "front-lot-logo.png"
    color = "#0000FF"
  },
  {
    name = "Back Lot"
    allowed_list = "back-lot-allowed.csv"
    visitor_list = "back-lot-visitors.csv"
    color = "#00FF00"
  }
]
```

## Legacy Support (`config.ini`)
The app maintains backward compatibility with the original INI format. If `parked.conf` is missing or invalid, the app will attempt to load `config.ini`. Go [LEGACY.md](here) for details on the legacy format.
