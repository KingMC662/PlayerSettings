# PlayerSettingsBridge

Addon so the PlayerSettings toggles take effect with your other plugins.

## Build (needs a PC with JDK 21 + Maven, and internet)
    mvn -q package
Jar: target/PlayerSettingsBridge-1.0.0.jar -> put in plugins/ next to PlayerSettings.jar,
PlaceholderAPI and ProtocolLib. Restart. Check the console for "PlayerSettingsBridge enabled."

## Works (needs testing on your server)
public_chat, chat_server_message, private_message, payments, tpa_requests, tpa_here_requests,
team_invites, duel_requests, pay_alerts, auction_alerts, order_notifications, bounty_alerts,
hotbar_server_message, player_visibility, scoreboard (via TAB), totem/explosion particles.
Message patterns are regexes in config.yml; adjust them if a toggle does not catch a message.

## Not implemented
fast_crystals, quick_auction_buy, tpa_confirm_menus, worth_display, random_coords,
sound_notifications, after_duel_songs, quiet_spawn, team_chat, /reply filtering.
(No safe hook exists in the plugins you have.)
