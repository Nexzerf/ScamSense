// Material Design Icons (Rounded), Apache License 2.0 — https://github.com/google/material-design-icons
const ICONS = {"mic":["M12 14c1.66 0 3-1.34 3-3V5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.91-3c-.49 0-.9.36-.98.85C16.52 14.2 14.47 16 12 16s-4.52-1.8-4.93-4.15a.998.998 0 0 0-.98-.85c-.61 0-1.09.54-1 1.14.49 3 2.89 5.35 5.91 5.78V20c0 .55.45 1 1 1s1-.45 1-1v-2.08a6.993 6.993 0 0 0 5.91-5.78c.1-.6-.39-1.14-1-1.14z"],"settings":["M19.5 12c0-.23-.01-.45-.03-.68l1.86-1.41c.4-.3.51-.86.26-1.3l-1.87-3.23a.987.987 0 0 0-1.25-.42l-2.15.91c-.37-.26-.76-.49-1.17-.68l-.29-2.31c-.06-.5-.49-.88-.99-.88h-3.73c-.51 0-.94.38-1 .88l-.29 2.31c-.41.19-.8.42-1.17.68l-2.15-.91c-.46-.2-1-.02-1.25.42L2.41 8.62c-.25.44-.14.99.26 1.3l1.86 1.41a7.343 7.343 0 0 0 0 1.35l-1.86 1.41c-.4.3-.51.86-.26 1.3l1.87 3.23c.25.44.79.62 1.25.42l2.15-.91c.37.26.76.49 1.17.68l.29 2.31c.06.5.49.88.99.88h3.73c.5 0 .93-.38.99-.88l.29-2.31c.41-.19.8-.42 1.17-.68l2.15.91c.46.2 1 .02 1.25-.42l1.87-3.23c.25-.44.14-.99-.26-1.3l-1.86-1.41c.03-.23.04-.45.04-.68zm-7.46 3.5c-1.93 0-3.5-1.57-3.5-3.5s1.57-3.5 3.5-3.5 3.5 1.57 3.5 3.5-1.57 3.5-3.5 3.5z"],"link":["M17 7h-3c-.55 0-1 .45-1 1s.45 1 1 1h3c1.65 0 3 1.35 3 3s-1.35 3-3 3h-3c-.55 0-1 .45-1 1s.45 1 1 1h3c2.76 0 5-2.24 5-5s-2.24-5-5-5zm-9 5c0 .55.45 1 1 1h6c.55 0 1-.45 1-1s-.45-1-1-1H9c-.55 0-1 .45-1 1zm2 3H7c-1.65 0-3-1.35-3-3s1.35-3 3-3h3c.55 0 1-.45 1-1s-.45-1-1-1H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h3c.55 0 1-.45 1-1s-.45-1-1-1z"],"call":["m19.23 15.26-2.54-.29a1.99 1.99 0 0 0-1.64.57l-1.84 1.84a15.045 15.045 0 0 1-6.59-6.59l1.85-1.85c.43-.43.64-1.03.57-1.64l-.29-2.52a2.001 2.001 0 0 0-1.99-1.77H5.03c-1.13 0-2.07.94-2 2.07.53 8.54 7.36 15.36 15.89 15.89 1.13.07 2.07-.87 2.07-2v-1.73c.01-1.01-.75-1.86-1.76-1.98z"],"payments":["M23 8v10c0 1.1-.9 2-2 2H5c-.55 0-1-.45-1-1s.45-1 1-1h16V8c0-.55.45-1 1-1s1 .45 1 1zM4 16c-1.66 0-3-1.34-3-3V7c0-1.66 1.34-3 3-3h12c1.66 0 3 1.34 3 3v7c0 1.1-.9 2-2 2H4zm3-6c0 1.66 1.34 3 3 3s3-1.34 3-3-1.34-3-3-3-3 1.34-3 3z"],"chevron_right":["M9.29 6.71a.996.996 0 0 0 0 1.41L13.17 12l-3.88 3.88a.996.996 0 1 0 1.41 1.41l4.59-4.59a.996.996 0 0 0 0-1.41L10.7 6.7c-.38-.38-1.02-.38-1.41.01z"],"arrow_back":["M19 11H7.83l4.88-4.88c.39-.39.39-1.03 0-1.42a.996.996 0 0 0-1.41 0l-6.59 6.59a.996.996 0 0 0 0 1.41l6.59 6.59a.996.996 0 1 0 1.41-1.41L7.83 13H19c.55 0 1-.45 1-1s-.45-1-1-1z"],"close":["M18.3 5.71a.996.996 0 0 0-1.41 0L12 10.59 7.11 5.7A.996.996 0 1 0 5.7 7.11L10.59 12 5.7 16.89a.996.996 0 1 0 1.41 1.41L12 13.41l4.89 4.89a.996.996 0 1 0 1.41-1.41L13.41 12l4.89-4.89c.38-.38.38-1.02 0-1.4z"],"search":["M15.5 14h-.79l-.28-.27a6.5 6.5 0 0 0 1.48-5.34c-.47-2.78-2.79-5-5.59-5.34a6.505 6.505 0 0 0-7.27 7.27c.34 2.8 2.56 5.12 5.34 5.59a6.5 6.5 0 0 0 5.34-1.48l.27.28v.79l4.25 4.25c.41.41 1.08.41 1.49 0 .41-.41.41-1.08 0-1.49L15.5 14zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"],"content_paste":["M19 2h-4.18C14.4.84 13.3 0 12 0S9.6.84 9.18 2H5c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-7 0c.55 0 1 .45 1 1s-.45 1-1 1-1-.45-1-1 .45-1 1-1zm6 18H6c-.55 0-1-.45-1-1V5c0-.55.45-1 1-1h1v1c0 1.1.9 2 2 2h6c1.1 0 2-.9 2-2V4h1c.55 0 1 .45 1 1v14c0 .55-.45 1-1 1z"],"edit":["M3 17.46v3.04c0 .28.22.5.5.5h3.04c.13 0 .26-.05.35-.15L17.81 9.94l-3.75-3.75L3.15 17.1c-.1.1-.15.22-.15.36zM20.71 7.04a.996.996 0 0 0 0-1.41l-2.34-2.34a.996.996 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z"],"history":["M13.26 3C8.17 2.86 4 6.95 4 12H2.21c-.45 0-.67.54-.35.85l2.79 2.8c.2.2.51.2.71 0l2.79-2.8a.5.5 0 0 0-.36-.85H6c0-3.9 3.18-7.05 7.1-7 3.72.05 6.85 3.18 6.9 6.9.05 3.91-3.1 7.1-7 7.1-1.61 0-3.1-.55-4.28-1.48a.994.994 0 0 0-1.32.08c-.42.42-.39 1.13.08 1.49A8.858 8.858 0 0 0 13 21c5.05 0 9.14-4.17 9-9.26-.13-4.69-4.05-8.61-8.74-8.74zm-.51 5c-.41 0-.75.34-.75.75v3.68c0 .35.19.68.49.86l3.12 1.85c.36.21.82.09 1.03-.26.21-.36.09-.82-.26-1.03l-2.88-1.71v-3.4c0-.4-.34-.74-.75-.74z"],"home":["M10 19v-5h4v5c0 .55.45 1 1 1h3c.55 0 1-.45 1-1v-7h1.7c.46 0 .68-.57.33-.87L12.67 3.6c-.38-.34-.96-.34-1.34 0l-8.36 7.53c-.34.3-.13.87.33.87H5v7c0 .55.45 1 1 1h3c.55 0 1-.45 1-1z"],"shield":["m11.3 2.26-6 2.25C4.52 4.81 4 5.55 4 6.39v4.7c0 4.83 3.13 9.37 7.43 10.75.37.12.77.12 1.14 0 4.3-1.38 7.43-5.91 7.43-10.75v-4.7a2 2 0 0 0-1.3-1.87l-6-2.25c-.45-.18-.95-.18-1.4-.01z"],"notifications":["M12 22c1.1 0 2-.9 2-2h-4a2 2 0 0 0 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-1.29 1.29c-.63.63-.19 1.71.7 1.71h13.17c.89 0 1.34-1.08.71-1.71L18 16z"],"check_circle":["M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zM9.29 16.29 5.7 12.7a.996.996 0 1 1 1.41-1.41L10 14.17l6.88-6.88a.996.996 0 1 1 1.41 1.41l-7.59 7.59a.996.996 0 0 1-1.41 0z"],"info":["M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 15c-.55 0-1-.45-1-1v-4c0-.55.45-1 1-1s1 .45 1 1v4c0 .55-.45 1-1 1zm1-8h-2V7h2v2z"],"share":["M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z"],"block":["M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zM4 12c0-4.42 3.58-8 8-8 1.85 0 3.55.63 4.9 1.69L5.69 16.9A7.902 7.902 0 0 1 4 12zm8 8c-1.85 0-3.55-.63-4.9-1.69L18.31 7.1A7.902 7.902 0 0 1 20 12c0 4.42-3.58 8-8 8z"],"sms":["M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zM9 11H7V9h2v2zm4 0h-2V9h2v2zm4 0h-2V9h2v2z"],"mail":["M20 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm-.4 4.25-6.54 4.09c-.65.41-1.47.41-2.12 0L4.4 8.25a.85.85 0 1 1 .9-1.44L12 11l6.7-4.19a.85.85 0 1 1 .9 1.44z"],"support_agent":["M21 12.22C21 6.73 16.74 3 12 3c-4.69 0-9 3.65-9 9.28-.6.34-1 .98-1 1.72v2c0 1.1.9 2 2 2 .55 0 1-.45 1-1v-4.81c0-3.83 2.95-7.18 6.78-7.29a7.007 7.007 0 0 1 7.22 7V19h-7c-.55 0-1 .45-1 1s.45 1 1 1h7c1.1 0 2-.9 2-2v-1.22c.59-.31 1-.92 1-1.64v-2.3c0-.7-.41-1.31-1-1.62z","M18 11.03A6.04 6.04 0 0 0 12.05 6c-3.03 0-6.29 2.51-6.03 6.45a8.075 8.075 0 0 0 4.86-5.89c1.31 2.63 4 4.44 7.12 4.47z"],"call_end":["m4.51 15.48 2-1.59c.48-.38.76-.96.76-1.57v-2.6c3.02-.98 6.29-.99 9.32 0v2.61c0 .61.28 1.19.76 1.57l1.99 1.58c.8.63 1.94.57 2.66-.15l1.22-1.22c.8-.8.8-2.13-.05-2.88-6.41-5.66-16.07-5.66-22.48 0-.85.75-.85 2.08-.05 2.88l1.22 1.22c.71.72 1.85.78 2.65.15z"],"hearing":["M17 20c-.29 0-.56-.06-.76-.15-.71-.37-1.21-.88-1.71-2.38-.51-1.56-1.47-2.29-2.39-3-.79-.61-1.61-1.24-2.32-2.53C9.29 10.98 9 9.93 9 9c0-2.8 2.2-5 5-5 2.56 0 4.63 1.85 4.95 4.31.06.4.41.69.82.69h.34c.5 0 .89-.44.83-.94C20.49 4.59 17.61 2 14 2c-3.93 0-7 3.07-7 7 0 1.26.38 2.65 1.07 3.9.91 1.65 1.98 2.48 2.85 3.15.81.62 1.39 1.07 1.71 2.05.6 1.82 1.37 2.84 2.73 3.55a4.007 4.007 0 0 0 5.5-2.58.845.845 0 0 0-.81-1.07h-.35c-.38 0-.68.27-.81.63-.26.79-1.01 1.37-1.89 1.37zM6.97 1.97a1.01 1.01 0 0 0-1.5.07C3.93 3.94 3 6.36 3 9s.93 5.06 2.47 6.95c.38.46 1.07.5 1.49.08.36-.36.39-.93.07-1.32C5.77 13.16 5 11.17 5 9s.77-4.16 2.04-5.7c.33-.4.29-.97-.07-1.33zM11.5 9a2.5 2.5 0 0 0 5 0 2.5 2.5 0 0 0-5 0z"],"lock":["M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zM9 8V6c0-1.66 1.34-3 3-3s3 1.34 3 3v2H9z"],"family_restroom":["M16 4c0-1.11.89-2 2-2s2 .89 2 2-.89 2-2 2-2-.89-2-2zm4 17v-5h1.11c.68 0 1.16-.67.95-1.32l-2.1-6.31A2.01 2.01 0 0 0 18.06 7h-.12a2 2 0 0 0-1.9 1.37l-.86 2.58c1.08.6 1.82 1.73 1.82 3.05v8h2c.55 0 1-.45 1-1zm-7.5-9.5c.83 0 1.5-.67 1.5-1.5s-.67-1.5-1.5-1.5S11 9.17 11 10s.67 1.5 1.5 1.5zM5.5 6c1.11 0 2-.89 2-2s-.89-2-2-2-2 .89-2 2 .89 2 2 2zm2 15v-6H8c.55 0 1-.45 1-1V9c0-1.1-.9-2-2-2H4c-1.1 0-2 .9-2 2v5c0 .55.45 1 1 1h.5v6c0 .55.45 1 1 1h2c.55 0 1-.45 1-1zm2.5-7v3c0 .55.45 1 1 1v3c0 .55.45 1 1 1h1c.55 0 1-.45 1-1v-3c.55 0 1-.45 1-1v-3c0-.82-.68-1.5-1.5-1.5h-2c-.82 0-1.5.68-1.5 1.5"],"verified_user":["m11.19 1.36-7 3.11C3.47 4.79 3 5.51 3 6.3V11c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V6.3c0-.79-.47-1.51-1.19-1.83l-7-3.11c-.51-.23-1.11-.23-1.62 0zm-1.9 14.93L6.7 13.7a.996.996 0 1 1 1.41-1.41L10 14.17l5.88-5.88a.996.996 0 1 1 1.41 1.41l-6.59 6.59a.996.996 0 0 1-1.41 0z"],"gpp_maybe":["m11.3 2.26-6 2.25C4.52 4.81 4 5.55 4 6.39v4.7c0 5.05 3.41 9.76 8 10.91 4.59-1.15 8-5.86 8-10.91v-4.7a2 2 0 0 0-1.3-1.87l-6-2.25c-.45-.18-.95-.18-1.4-.01zM12 16c-.55 0-1-.45-1-1s.45-1 1-1 1 .45 1 1-.45 1-1 1zm0-4c-.55 0-1-.45-1-1V8c0-.55.45-1 1-1s1 .45 1 1v3c0 .55-.45 1-1 1z"],"error_outline":["M12 7c.55 0 1 .45 1 1v4c0 .55-.45 1-1 1s-1-.45-1-1V8c0-.55.45-1 1-1zm-.01-5C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 2zM12 20c-4.42 0-8-3.58-8-8s3.58-8 8-8 8 3.58 8 8-3.58 8-8 8zm1-3h-2v-2h2v2z"],"text_fields":["M2.5 5.5C2.5 6.33 3.17 7 4 7h3.5v10.5c0 .83.67 1.5 1.5 1.5s1.5-.67 1.5-1.5V7H14c.83 0 1.5-.67 1.5-1.5S14.83 4 14 4H4c-.83 0-1.5.67-1.5 1.5zM20 9h-6c-.83 0-1.5.67-1.5 1.5S13.17 12 14 12h1.5v5.5c0 .83.67 1.5 1.5 1.5s1.5-.67 1.5-1.5V12H20c.83 0 1.5-.67 1.5-1.5S20.83 9 20 9z"],"dark_mode":["M11.01 3.05C6.51 3.54 3 7.36 3 12a9 9 0 0 0 9 9c4.63 0 8.45-3.5 8.95-8 .09-.79-.78-1.42-1.54-.95A5.403 5.403 0 0 1 11.1 7.5c0-1.06.31-2.06.84-2.89.45-.67-.04-1.63-.93-1.56z"],"light_mode":["M12 7c-2.76 0-5 2.24-5 5s2.24 5 5 5 5-2.24 5-5-2.24-5-5-5zM2 13h2c.55 0 1-.45 1-1s-.45-1-1-1H2c-.55 0-1 .45-1 1s.45 1 1 1zm18 0h2c.55 0 1-.45 1-1s-.45-1-1-1h-2c-.55 0-1 .45-1 1s.45 1 1 1zM11 2v2c0 .55.45 1 1 1s1-.45 1-1V2c0-.55-.45-1-1-1s-1 .45-1 1zm0 18v2c0 .55.45 1 1 1s1-.45 1-1v-2c0-.55-.45-1-1-1s-1 .45-1 1zM5.99 4.58a.996.996 0 0 0-1.41 0 .996.996 0 0 0 0 1.41l1.06 1.06c.39.39 1.03.39 1.41 0s.39-1.03 0-1.41L5.99 4.58zm12.37 12.37a.996.996 0 0 0-1.41 0 .996.996 0 0 0 0 1.41l1.06 1.06c.39.39 1.03.39 1.41 0a.996.996 0 0 0 0-1.41l-1.06-1.06zm1.06-10.96a.996.996 0 0 0 0-1.41.996.996 0 0 0-1.41 0l-1.06 1.06c-.39.39-.39 1.03 0 1.41s1.03.39 1.41 0l1.06-1.06zM7.05 18.36a.996.996 0 0 0 0-1.41.996.996 0 0 0-1.41 0l-1.06 1.06c-.39.39-.39 1.03 0 1.41s1.03.39 1.41 0l1.06-1.06z"],"brightness_auto":["M10.85 12.65h2.3L12 9l-1.15 3.65zM20 8.69V6c0-1.1-.9-2-2-2h-2.69l-1.9-1.9c-.78-.78-2.05-.78-2.83 0L8.69 4H6c-1.1 0-2 .9-2 2v2.69l-1.9 1.9c-.78.78-.78 2.05 0 2.83l1.9 1.9V18c0 1.1.9 2 2 2h2.69l1.9 1.9c.78.78 2.05.78 2.83 0l1.9-1.9H18c1.1 0 2-.9 2-2v-2.69l1.9-1.9c.78-.78.78-2.05 0-2.83L20 8.69zm-5.91 6.71L13.6 14h-3.2l-.49 1.4c-.13.36-.46.6-.84.6a.888.888 0 0 1-.84-1.19l2.44-6.86c.2-.57.73-.95 1.33-.95.6 0 1.13.38 1.34.94l2.44 6.86a.888.888 0 0 1-.84 1.19.874.874 0 0 1-.85-.59z"],"save":["M17.59 3.59c-.38-.38-.89-.59-1.42-.59H5a2 2 0 0 0-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V7.83c0-.53-.21-1.04-.59-1.41l-2.82-2.83zM12 19c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3zm1-10H7c-1.1 0-2-.9-2-2s.9-2 2-2h6c1.1 0 2 .9 2 2s-.9 2-2 2z"],"chat":["M20 2H4c-1.1 0-1.99.9-1.99 2L2 22l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zM7 9h10c.55 0 1 .45 1 1s-.45 1-1 1H7c-.55 0-1-.45-1-1s.45-1 1-1zm6 5H7c-.55 0-1-.45-1-1s.45-1 1-1h6c.55 0 1 .45 1 1s-.45 1-1 1zm4-6H7c-.55 0-1-.45-1-1s.45-1 1-1h10c.55 0 1 .45 1 1s-.45 1-1 1z"],"fullscreen":["M6 14c-.55 0-1 .45-1 1v3c0 .55.45 1 1 1h3c.55 0 1-.45 1-1s-.45-1-1-1H7v-2c0-.55-.45-1-1-1zm0-4c.55 0 1-.45 1-1V7h2c.55 0 1-.45 1-1s-.45-1-1-1H6c-.55 0-1 .45-1 1v3c0 .55.45 1 1 1zm11 7h-2c-.55 0-1 .45-1 1s.45 1 1 1h3c.55 0 1-.45 1-1v-3c0-.55-.45-1-1-1s-1 .45-1 1v2zM14 6c0 .55.45 1 1 1h2v2c0 .55.45 1 1 1s1-.45 1-1V6c0-.55-.45-1-1-1h-3c-.55 0-1 .45-1 1z"],"battery_charging_full":["M15.67 4H14V3c0-.55-.45-1-1-1h-2c-.55 0-1 .45-1 1v1H8.33C7.6 4 7 4.6 7 5.33v15.33C7 21.4 7.6 22 8.34 22h7.32c.74 0 1.34-.6 1.34-1.33V5.33C17 4.6 16.4 4 15.67 4zm-1.06 9.24-2.67 5c-.24.45-.94.28-.94-.24v-3.5H9.83a.5.5 0 0 1-.44-.74l2.67-5c.24-.45.94-.28.94.24v3.5h1.17c.37 0 .62.4.44.74z"],"download":["M16.59 9H15V4c0-.55-.45-1-1-1h-4c-.55 0-1 .45-1 1v5H7.41c-.89 0-1.34 1.08-.71 1.71l4.59 4.59c.39.39 1.02.39 1.41 0l4.59-4.59c.63-.63.19-1.71-.7-1.71zM5 19c0 .55.45 1 1 1h12c.55 0 1-.45 1-1s-.45-1-1-1H6c-.55 0-1 .45-1 1z"],"wifi":["M2.06 10.06c.51.51 1.32.56 1.87.1 4.67-3.84 11.45-3.84 16.13-.01.56.46 1.38.42 1.89-.09.59-.59.55-1.57-.1-2.1-5.71-4.67-13.97-4.67-19.69 0-.65.52-.7 1.5-.1 2.1zm7.76 7.76 1.47 1.47c.39.39 1.02.39 1.41 0l1.47-1.47c.47-.47.37-1.28-.23-1.59a4.28 4.28 0 0 0-3.91 0c-.57.31-.68 1.12-.21 1.59zm-3.73-3.73c.49.49 1.26.54 1.83.13a7.064 7.064 0 0 1 8.16 0c.57.4 1.34.36 1.83-.13l.01-.01c.6-.6.56-1.62-.13-2.11-3.44-2.49-8.13-2.49-11.58 0-.69.5-.73 1.51-.12 2.12z"],"radio_button_unchecked":["M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.42 0-8-3.58-8-8s3.58-8 8-8 8 3.58 8 8-3.58 8-8 8z"],"cancel":["M12 2C6.47 2 2 6.47 2 12s4.47 10 10 10 10-4.47 10-10S17.53 2 12 2zm4.3 14.3a.996.996 0 0 1-1.41 0L12 13.41 9.11 16.3a.996.996 0 1 1-1.41-1.41L10.59 12 7.7 9.11A.996.996 0 1 1 9.11 7.7L12 10.59l2.89-2.89a.996.996 0 1 1 1.41 1.41L13.41 12l2.89 2.89c.38.38.38 1.02 0 1.41z"],"phone_callback":["m19.23 15.26-2.54-.29a1.99 1.99 0 0 0-1.64.57l-1.84 1.84a15.045 15.045 0 0 1-6.59-6.59l1.85-1.85c.43-.43.64-1.03.57-1.64l-.29-2.52a2.001 2.001 0 0 0-1.99-1.77H5.03c-1.13 0-2.07.94-2 2.07.53 8.54 7.36 15.36 15.89 15.89 1.13.07 2.07-.87 2.07-2v-1.73c.01-1.01-.75-1.86-1.76-1.98zM13 11h4c.55 0 1-.45 1-1s-.45-1-1-1h-1.59l4.31-4.31a.996.996 0 1 0-1.41-1.41L14 7.59V6c0-.55-.45-1-1-1s-1 .45-1 1v4c0 .55.45 1 1 1z"],"check":["M9 16.17 5.53 12.7a.996.996 0 1 0-1.41 1.41l4.18 4.18c.39.39 1.02.39 1.41 0L20.29 7.71a.996.996 0 1 0-1.41-1.41L9 16.17z"],"person":["M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v1c0 .55.45 1 1 1h14c.55 0 1-.45 1-1v-1c0-2.66-5.33-4-8-4z"],"person_search":["M10.35 14.01C7.62 13.91 2 15.27 2 18v1c0 .55.45 1 1 1h8.54c-2.47-2.76-1.23-5.89-1.19-5.99zm9.08 4.01c.47-.8.7-1.77.48-2.82-.34-1.64-1.72-2.95-3.38-3.16-2.63-.34-4.85 1.87-4.5 4.5.22 1.66 1.52 3.04 3.16 3.38 1.05.22 2.02-.01 2.82-.48l1.86 1.86a.996.996 0 1 0 1.41-1.41l-1.85-1.87zM16 18c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z"],"check_box":["M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-8.29 13.29a.996.996 0 0 1-1.41 0L5.71 12.7a.996.996 0 1 1 1.41-1.41L10 14.17l6.88-6.88a.996.996 0 1 1 1.41 1.41l-7.58 7.59z"],"check_box_outline_blank":["M18 19H6c-.55 0-1-.45-1-1V6c0-.55.45-1 1-1h12c.55 0 1 .45 1 1v12c0 .55-.45 1-1 1zm1-16H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2z"],"money_off":["M12.5 6.9c1.42 0 2.13.54 2.39 1.4.13.43.56.7 1.01.7h.06c.7 0 1.22-.71.97-1.36-.44-1.15-1.41-2.08-2.93-2.45V4.5c0-.83-.67-1.5-1.5-1.5S11 3.67 11 4.5v.66c-.39.08-.75.21-1.1.36l1.51 1.51c.32-.08.69-.13 1.09-.13zM4.77 4.62a.996.996 0 0 0 0 1.41L7.5 8.77c0 2.08 1.56 3.22 3.91 3.91l3.51 3.51c-.34.49-1.05.91-2.42.91-1.65 0-2.5-.59-2.83-1.43-.15-.39-.49-.67-.9-.67H8.6c-.72 0-1.24.74-.95 1.39.59 1.33 1.89 2.12 3.36 2.44v.67c0 .83.67 1.5 1.5 1.5s1.5-.67 1.5-1.5v-.65c.96-.18 1.83-.55 2.46-1.12l1.51 1.51a.996.996 0 1 0 1.41-1.41L6.18 4.62a.996.996 0 0 0-1.41 0z"],"app_shortcut":["M17 18H7V6h10v1h2V3c0-1.1-.9-2-2-2H7c-1.1 0-2 .9-2 2v18c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2v-4h-2v1zm3.38-8.38.4.87c.09.2.37.2.46 0l.4-.87.87-.4c.2-.09.2-.37 0-.46l-.87-.4-.4-.87c-.09-.2-.37-.2-.46 0l-.4.87-.87.4c-.2.09-.2.37 0 .46l.87.4z","m15.54 9-.79 1.75-1.75.79a.5.5 0 0 0 0 .91l1.75.79.79 1.76a.5.5 0 0 0 .91 0l.79-1.75 1.76-.79a.5.5 0 0 0 0-.91l-1.75-.79L16.46 9a.508.508 0 0 0-.92 0zm5.23 4.5-.4.87-.87.4c-.2.09-.2.37 0 .46l.87.4.4.87c.09.2.37.2.46 0l.4-.87.87-.4c.2-.09.2-.37 0-.46l-.87-.4-.4-.87a.257.257 0 0 0-.46 0z"],"delete":["M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V9c0-1.1-.9-2-2-2H8c-1.1 0-2 .9-2 2v10zM18 4h-2.5l-.71-.71c-.18-.18-.44-.29-.7-.29H9.91c-.26 0-.52.11-.7.29L8.5 4H6c-.55 0-1 .45-1 1s.45 1 1 1h12c.55 0 1-.45 1-1s-.45-1-1-1z"],"healing":["m17.73 12.02 3.98-3.98a.996.996 0 0 0 0-1.41l-4.34-4.34a.996.996 0 0 0-1.41 0l-3.98 3.98L8 2.29a1.001 1.001 0 0 0-1.41 0L2.25 6.63a.996.996 0 0 0 0 1.41l3.98 3.98L2.25 16a.996.996 0 0 0 0 1.41l4.34 4.34c.39.39 1.02.39 1.41 0l3.98-3.98 3.98 3.98c.2.2.45.29.71.29.26 0 .51-.1.71-.29l4.34-4.34a.996.996 0 0 0 0-1.41l-3.99-3.98zM12 9c.55 0 1 .45 1 1s-.45 1-1 1-1-.45-1-1 .45-1 1-1zm-4.71 1.96L3.66 7.34l3.63-3.63 3.62 3.62-3.62 3.63zM10 13c-.55 0-1-.45-1-1s.45-1 1-1 1 .45 1 1-.45 1-1 1zm2 2c-.55 0-1-.45-1-1s.45-1 1-1 1 .45 1 1-.45 1-1 1zm2-4c.55 0 1 .45 1 1s-.45 1-1 1-1-.45-1-1 .45-1 1-1zm2.66 9.34-3.63-3.62 3.63-3.63 3.62 3.62-3.62 3.63z"],"local_police":["m14.5 12.59.63 2.73c.1.43-.37.77-.75.54L12 14.42l-2.39 1.44a.502.502 0 0 1-.75-.54l.64-2.72-2.1-1.81a.5.5 0 0 1 .28-.88l2.78-.24 1.08-2.56c.17-.41.75-.41.92 0l1.08 2.55 2.78.24a.5.5 0 0 1 .28.88l-2.1 1.81zM4.19 4.47C3.47 4.79 3 5.51 3 6.3V11c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V6.3c0-.79-.47-1.51-1.19-1.83l-7-3.11c-.52-.23-1.11-.23-1.62 0l-7 3.11z"],"pan_tool":["M21.5 4c-.83 0-1.5.67-1.5 1.5v5c0 .28-.22.5-.5.5s-.5-.22-.5-.5v-8c0-.83-.67-1.5-1.5-1.5S16 1.67 16 2.5v8c0 .28-.22.5-.5.5s-.5-.22-.5-.5v-9c0-.83-.67-1.5-1.5-1.5S12 .67 12 1.5v8.99c0 .28-.22.5-.5.5s-.5-.22-.5-.5V4.5c0-.83-.67-1.5-1.5-1.5S8 3.67 8 4.5v11.41l-4.12-2.35c-.58-.33-1.3-.24-1.78.22-.6.58-.62 1.54-.03 2.13l6.78 6.89c.75.77 1.77 1.2 2.85 1.2H19c2.21 0 4-1.79 4-4V5.5c0-.83-.67-1.5-1.5-1.5z"],"photo_camera":["M20 4h-3.17l-1.24-1.35A1.99 1.99 0 0 0 14.12 2H9.88c-.56 0-1.1.24-1.48.65L7.17 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm-8 13c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5z"],"account_balance":["M4 11.5v4c0 .83.67 1.5 1.5 1.5S7 16.33 7 15.5v-4c0-.83-.67-1.5-1.5-1.5S4 10.67 4 11.5zm6 0v4c0 .83.67 1.5 1.5 1.5s1.5-.67 1.5-1.5v-4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5zM3.5 22h16c.83 0 1.5-.67 1.5-1.5s-.67-1.5-1.5-1.5h-16c-.83 0-1.5.67-1.5 1.5S2.67 22 3.5 22zM16 11.5v4c0 .83.67 1.5 1.5 1.5s1.5-.67 1.5-1.5v-4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5zM10.57 1.49l-7.9 4.16c-.41.21-.67.64-.67 1.1C2 7.44 2.56 8 3.25 8h16.51C20.44 8 21 7.44 21 6.75c0-.46-.26-.89-.67-1.1l-7.9-4.16c-.58-.31-1.28-.31-1.86 0z"],"mark_chat_read":["M18.05 19.29a.996.996 0 0 1-1.41 0l-2.12-2.12a.996.996 0 1 1 1.41-1.41l1.41 1.41 3.54-3.54a.996.996 0 1 1 1.41 1.41l-4.24 4.25zM12 17a6.995 6.995 0 0 1 10-6.32V4c0-1.1-.9-2-2-2H4c-1.1 0-2 .9-2 2v18l4-4h6c0-.17.01-.33.03-.5-.02-.17-.03-.33-.03-.5z"],"date_range":["M19 4h-1V3c0-.55-.45-1-1-1s-1 .45-1 1v1H8V3c0-.55-.45-1-1-1s-1 .45-1 1v1H5c-1.11 0-1.99.9-1.99 2L3 20a2 2 0 0 0 2 2h14c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 15c0 .55-.45 1-1 1H6c-.55 0-1-.45-1-1V9h14v10zM7 11h2v2H7zm4 0h2v2h-2zm4 0h2v2h-2z"],"admin_panel_settings":["M17 11c.34 0 .67.04 1 .09V7.58c0-.8-.47-1.52-1.2-1.83l-5.5-2.4c-.51-.22-1.09-.22-1.6 0l-5.5 2.4C3.47 6.07 3 6.79 3 7.58v3.6c0 4.54 3.2 8.79 7.5 9.82.55-.13 1.08-.32 1.6-.55-.69-.98-1.1-2.17-1.1-3.45 0-3.31 2.69-6 6-6z","M17 13c-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4-1.79-4-4-4zm0 1.38c.62 0 1.12.51 1.12 1.12s-.51 1.12-1.12 1.12-1.12-.51-1.12-1.12.5-1.12 1.12-1.12zm0 5.37c-.93 0-1.74-.46-2.24-1.17.05-.72 1.51-1.08 2.24-1.08s2.19.36 2.24 1.08c-.5.71-1.31 1.17-2.24 1.17z"],"touch_app":["M8.79 9.24V5.5a2.5 2.5 0 0 1 5 0v3.74c1.21-.81 2-2.18 2-3.74 0-2.49-2.01-4.5-4.5-4.5s-4.5 2.01-4.5 4.5c0 1.56.79 2.93 2 3.74zm5.5 2.47c-.28-.14-.58-.21-.89-.21h-.61v-6c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v10.74l-3.44-.72c-.37-.08-.76.04-1.03.31-.43.44-.43 1.14 0 1.58l4.01 4.01c.38.37.89.58 1.42.58h6.1c1 0 1.84-.73 1.98-1.72l.63-4.47c.12-.85-.32-1.69-1.09-2.07l-4.08-2.03z"],"gpp_good":["m11.3 2.26-6 2.25C4.52 4.81 4 5.55 4 6.39v4.71c0 5.05 3.41 9.76 8 10.91 4.59-1.15 8-5.86 8-10.91V6.39a2 2 0 0 0-1.3-1.87l-6-2.25c-.45-.18-.95-.18-1.4-.01zm-1.07 12.57-2.12-2.12a.996.996 0 1 1 1.41-1.41l1.41 1.41 3.54-3.54a.996.996 0 1 1 1.41 1.41l-4.24 4.24c-.38.4-1.02.4-1.41.01z"],"refresh":["M17.65 6.35a7.95 7.95 0 0 0-6.48-2.31c-3.67.37-6.69 3.35-7.1 7.02C3.52 15.91 7.27 20 12 20a7.98 7.98 0 0 0 7.21-4.56c.32-.67-.16-1.44-.9-1.44-.37 0-.72.2-.88.53a5.994 5.994 0 0 1-6.8 3.31c-2.22-.49-4.01-2.3-4.48-4.52A6.002 6.002 0 0 1 12 6c1.66 0 3.14.69 4.22 1.78l-1.51 1.51c-.63.63-.19 1.71.7 1.71H19c.55 0 1-.45 1-1V6.41c0-.89-1.08-1.34-1.71-.71l-.64.65z"],"app_settings_alt":["M17 18H7V6h10v1h2V3c0-1.1-.9-2-2-2L7 1.01C5.9 1.01 5 1.9 5 3v18c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2v-4h-2v1zm4-6c0-.13-.02-.26-.04-.39l.64-.48c.2-.15.26-.44.13-.66l-.57-.96a.495.495 0 0 0-.62-.2l-.72.3c-.2-.15-.42-.29-.65-.39l-.1-.77a.505.505 0 0 0-.49-.44l-1.12-.02c-.26 0-.47.18-.5.44l-.1.79c-.24.1-.45.23-.65.39l-.72-.3c-.23-.1-.5-.01-.62.2l-.57.96c-.13.22-.08.5.13.66l.64.48c-.05.13-.07.26-.07.39s.02.25.04.37l-.64.49c-.2.15-.26.43-.13.65l.56.97c.13.22.39.31.63.21l.73-.31c.2.16.42.3.67.4l.1.77c.03.25.24.44.5.44h1.12c.25 0 .46-.19.5-.44l.1-.77c.24-.1.46-.24.67-.4l.73.31c.23.1.5.01.63-.21l.56-.97c.13-.22.07-.5-.13-.65l-.64-.49c-.02-.12 0-.24 0-.37zm-3 1.5c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5z"],"android":["m17.6 9.48 1.84-3.18c.16-.31.04-.69-.26-.85a.637.637 0 0 0-.83.22l-1.88 3.24a11.463 11.463 0 0 0-8.94 0L5.65 5.67a.643.643 0 0 0-.87-.2c-.28.18-.37.54-.22.83L6.4 9.48A10.78 10.78 0 0 0 1 18h22a10.78 10.78 0 0 0-5.4-8.52zM7 15.25a1.25 1.25 0 1 1 0-2.5 1.25 1.25 0 0 1 0 2.5zm10 0a1.25 1.25 0 1 1 0-2.5 1.25 1.25 0 0 1 0 2.5z"]};
// OnTumMai mark (ยายแว่นดำ), generated by tools/logo/export_granny.py
const GRANNY_SVG = "<svg width=\"100\" height=\"100\" viewBox=\"0 0 100 100\" xmlns=\"http://www.w3.org/2000/svg\"><path d=\"M40.4,25 a9.6,9.6 0 1,0 19.2,0 a9.6,9.6 0 1,0 -19.2,0 Z\" fill=\"#E8ECF4\"/><path d=\"M26,55 a24,24 0 1,0 48,0 a24,24 0 1,0 -48,0 Z\" fill=\"#F7C9A4\"/><path d=\"M26,52 c0,-16.8 10.8,-26.4 24,-26.4 s24,9.6 24,26.4 c-6,-7.92 -14.4,-12 -24,-12 s-18.72,4.08 -24,12 Z\" fill=\"#E8ECF4\"/><path d=\"M25,49 h50 v4 h-50 Z\" fill=\"#0B1530\"/><path d=\"M29,53 h18 v4 h-18 Z\" fill=\"#0B1530\"/><path d=\"M53,53 h18 v4 h-18 Z\" fill=\"#0B1530\"/><path d=\"M31,57 h14 v4 h-14 Z\" fill=\"#0B1530\"/><path d=\"M55,57 h14 v4 h-14 Z\" fill=\"#0B1530\"/><path d=\"M32,53 h4 v4 h-4 Z\" fill=\"#FFFFFF\"/><path d=\"M56,53 h4 v4 h-4 Z\" fill=\"#FFFFFF\"/><path d=\"M44,68 q7,3 13,-2\" fill=\"none\" stroke=\"#9A4A2A\" stroke-width=\"3\" stroke-linecap=\"round\"/><path d=\"M64.5,80 a12,12 0 1,0 24,0 a12,12 0 1,0 -24,0 Z\" fill=\"#FFFFFF\"/><path d=\"M66.5,80 a10,10 0 1,0 20,0 a10,10 0 1,0 -20,0 Z\" fill=\"#FF5A4E\"/><path d=\"M72.6,75.6 a4,4 0 1,1 5.1,3.8 c-1.3,0.6 -1.8,1.3 -1.8,2.7\" fill=\"none\" stroke=\"#FFFFFF\" stroke-width=\"2.6\" stroke-linecap=\"round\"/><path d=\"M74.4,85.9 a1.5,1.5 0 1,0 3,0 a1.5,1.5 0 1,0 -3,0 Z\" fill=\"#FFFFFF\"/></svg>";
// OnTumMai — builds the whole app design in the open Figma file:
// colour variables, text styles, icons, logo, components, 30 screens and the prototype.
// Run it in an empty design file (Figma desktop: Plugins → Development → Import plugin from manifest).
// Mirrors the Android app (app/src/main/java/com/scamsense/app/ui).

const FONT = 'IBM Plex Sans Thai';
const W = 411, H = 891; // phone frame, dp
const PAGE_NAMES = { screens: '📱 App screens', components: '🧩 Components', foundations: '🎨 Foundations' };

// ------------------------------------------------------------------ helpers
const hex = h => { const n = parseInt(h.slice(1), 16); return { r: ((n >> 16) & 255) / 255, g: ((n >> 8) & 255) / 255, b: (n & 255) / 255 }; };
const WHITE = { type: 'SOLID', color: { r: 1, g: 1, b: 1 } };
let V = {}, R = {}, TS = {}, ICON = {}, FLOAT = null;
const paint = v => figma.variables.setBoundVariableForPaint({ type: 'SOLID', color: { r: 0, g: 0, b: 0 } }, 'color', v);
const fill = (n, v) => { n.fills = v === 'white' ? [WHITE] : v ? [paint(v)] : []; return n; };
const radius = (n, v) => { for (const k of ['topLeftRadius', 'topRightRadius', 'bottomLeftRadius', 'bottomRightRadius']) n.setBoundVariable(k, v); };
function al(dir, name, gap) {
  const f = figma.createFrame(); f.name = name || 'Auto layout'; f.layoutMode = dir; f.itemSpacing = gap || 0;
  f.primaryAxisSizingMode = 'AUTO'; f.counterAxisSizingMode = 'AUTO'; f.fills = []; f.clipsContent = false; return f;
}
function pad(f, a, b, c, d) { f.paddingTop = a; f.paddingRight = b === undefined ? a : b; f.paddingBottom = c === undefined ? a : c; f.paddingLeft = d === undefined ? (b === undefined ? a : b) : d; return f; }
function add(parent, child, fillW) { parent.appendChild(child); if (fillW !== false && parent.layoutMode && parent.layoutMode !== 'NONE' && 'layoutSizingHorizontal' in child) child.layoutSizingHorizontal = 'FILL'; return child; }
async function text(chars, style, color, width) {
  const t = figma.createText(); await t.setTextStyleIdAsync(TS[style].id); t.characters = chars; fill(t, color);
  if (width) { t.resize(width, t.height); t.textAutoResize = 'HEIGHT'; }
  return t;
}
function icon(name, color, size) {
  const i = ICON[name].createInstance(); i.resize(size || 24, size || 24);
  for (const g of i.findAll(n => n.name === 'glyph')) g.fills = color === 'white' ? [WHITE] : [paint(color)];
  return i;
}
const variant = (set, name) => set.children.find(n => n.name === name);
async function setPage(p) { await figma.setCurrentPageAsync(p); }

// ------------------------------------------------------------------ 1. pages
async function setupPages() {
  if (figma.root.children.some(p => p.name === PAGE_NAMES.screens)) throw new Error('ไฟล์นี้มี OnTumMai อยู่แล้ว ให้เปิดไฟล์ใหม่ที่ว่างแล้วรันอีกครั้ง');
  const first = figma.root.children[0];
  const empty = figma.root.children.length === 1 && first.children.length === 0;
  let screens = first;
  if (!empty) { try { screens = figma.createPage(); } catch (e) { screens = figma.currentPage; } }
  screens.name = PAGE_NAMES.screens;
  let components = null, foundations = null;
  try { components = figma.createPage(); components.name = PAGE_NAMES.components; } catch (e) { components = null; }
  try { foundations = figma.createPage(); foundations.name = PAGE_NAMES.foundations; } catch (e) { foundations = null; }
  // Page limit (Figma Starter allows 3): fall back to the screens page.
  return { screens, components: components || screens, foundations: foundations || screens, shared: !components };
}

// ------------------------------------------------------------------ 2. tokens
async function createTokens() {
  const col = figma.variables.createVariableCollection('OnTumMai / Color');
  const mode = col.modes[0].modeId; col.renameMode(mode, 'Light');
  const colors = {
    'primary': '#1F5EFF', 'on-primary': '#FFFFFF', 'primary-container': '#E6EEFF', 'on-primary-container': '#0A1F66',
    'background': '#F4F5F7', 'surface': '#FFFFFF', 'surface-variant': '#F1F3F6', 'on-surface': '#0B1530',
    'on-surface-variant': '#5B6475', 'outline': '#A9B0BD', 'outline-variant': '#ECEEF2',
    'risk/danger': '#C81E1E', 'risk/danger-container': '#FEE2E2', 'risk/on-danger-container': '#7F1D1D',
    'risk/warning': '#B45309', 'risk/warning-container': '#FEF3C7', 'risk/on-warning-container': '#78350F',
    'risk/safe': '#15803D', 'risk/safe-container': '#DCFCE7', 'risk/on-safe-container': '#14532D',
    'alert/red': '#C81E1E', 'alert/red-deep': '#7F1212', 'alert/green': '#0F7A4A', 'alert/green-deep': '#0A4A30',
    'brand/logo-fold': '#AFC4FF', 'brand/logo-tip': '#FF5A4E', 'brand/gradient-start': '#3B7BFF', 'brand/gradient-end': '#1546D9',
  };
  const key = { 'primary': 'primary', 'on-primary': 'onPrimary', 'primary-container': 'primaryC', 'on-primary-container': 'onPrimaryC', 'background': 'bg', 'surface': 'surface', 'surface-variant': 'surfaceV', 'on-surface': 'on', 'on-surface-variant': 'onV', 'outline': 'outline', 'outline-variant': 'outlineV', 'risk/danger': 'danger', 'risk/danger-container': 'dangerC', 'risk/on-danger-container': 'onDangerC', 'risk/warning': 'warn', 'risk/warning-container': 'warnC', 'risk/on-warning-container': 'onWarnC', 'risk/safe': 'safe', 'risk/safe-container': 'safeC', 'risk/on-safe-container': 'onSafeC', 'alert/red': 'red', 'alert/red-deep': 'redD', 'alert/green': 'green', 'alert/green-deep': 'greenD', 'brand/logo-fold': 'fold', 'brand/logo-tip': 'tip' };
  for (const [name, h] of Object.entries(colors)) {
    const v = figma.variables.createVariable(name, col, 'COLOR'); v.setValueForMode(mode, hex(h));
    v.scopes = /(^|\/)on-/.test(name) ? ['TEXT_FILL', 'SHAPE_FILL', 'STROKE_COLOR'] : ['FRAME_FILL', 'SHAPE_FILL', 'STROKE_COLOR', 'TEXT_FILL'];
    if (key[name]) V[key[name]] = v;
  }
  const dim = figma.variables.createVariableCollection('OnTumMai / Size');
  const dm = dim.modes[0].modeId; dim.renameMode(dm, 'Default');
  for (const [name, val, scopes, k] of [['space/screen', 20, ['GAP'], 'screen'], ['space/section', 14, ['GAP'], 'section'], ['radius/card', 24, ['CORNER_RADIUS'], 'card'], ['radius/row', 20, ['CORNER_RADIUS'], 'row'], ['radius/pill', 28, ['CORNER_RADIUS'], 'pill'], ['radius/chip', 14, ['CORNER_RADIUS'], 'chip']]) {
    const v = figma.variables.createVariable(name, dim, 'FLOAT'); v.setValueForMode(dm, val); v.scopes = scopes; R[k] = v;
  }
  const ramp = [
    ['display', 'Display/Small', 34, 'Bold', 1.3], ['headM', 'Headline/Medium', 26, 'Bold', 1.4], ['headS', 'Headline/Small', 23, 'SemiBold', 1.4],
    ['titleL', 'Title/Large', 21, 'SemiBold', 1.5], ['titleM', 'Title/Medium', 19, 'SemiBold', 1.5], ['titleS', 'Title/Small', 17, 'Medium', 1.5],
    ['bodyL', 'Body/Large', 18, 'Regular', 1.6], ['bodyM', 'Body/Medium', 16, 'Regular', 1.55], ['bodyS', 'Body/Small', 14, 'Regular', 1.5],
    ['labelL', 'Label/Large', 17, 'SemiBold', 1.4], ['labelM', 'Label/Medium', 15, 'Medium', 1.4], ['labelS', 'Label/Small', 13, 'Medium', 1.4],
  ];
  for (const [k, name, size, weight, lh] of ramp) {
    const t = figma.createTextStyle(); t.name = name; t.fontName = { family: FONT, style: weight }; t.fontSize = size;
    t.lineHeight = { unit: 'PIXELS', value: Math.round(size * lh) }; TS[k] = t;
  }
  FLOAT = figma.createEffectStyle(); FLOAT.name = 'Elevation/Floating';
  FLOAT.effects = [{ type: 'DROP_SHADOW', color: { r: 0.04, g: 0.08, b: 0.19, a: 0.12 }, offset: { x: 0, y: 6 }, radius: 20, spread: 0, visible: true, blendMode: 'NORMAL' }];
}

// ------------------------------------------------------------------ 3. icons + brand
let APP_ICON = null;
function createIcons(x0, y0) {
  const section = figma.createSection(); section.name = 'Icons (Material Rounded, 24)'; section.x = x0; section.y = y0;
  let i = 0;
  for (const [name, paths] of Object.entries(ICONS)) {
    const frame = figma.createNodeFromSvg('<svg width="24" height="24" viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg">' + paths.map(d => '<path d="' + d + '" fill="#000"/>').join('') + '</svg>');
    const comp = figma.createComponent(); comp.name = 'icon/' + name; comp.resize(24, 24); comp.fills = [];
    for (const v of [...frame.children]) { comp.appendChild(v); v.fills = [paint(V.on)]; v.name = 'glyph'; v.constraints = { horizontal: 'SCALE', vertical: 'SCALE' }; }
    frame.remove(); section.appendChild(comp); comp.x = 40 + (i % 12) * 56; comp.y = 60 + Math.floor(i / 12) * 56; ICON[name] = comp; i++;
  }
  section.resizeWithoutConstraints(40 + 12 * 56, 60 + Math.ceil(i / 12) * 56 + 20);
  // brand
  const brand = figma.createSection(); brand.name = 'Brand'; brand.x = x0; brand.y = y0 + section.height + 60;
  const mark = figma.createComponent(); mark.name = 'brand/mark (ยายแว่นดำ)'; mark.fills = []; mark.resize(100, 100);
  const lf = figma.createNodeFromSvg(GRANNY_SVG);
  [...lf.children].forEach(c => { mark.appendChild(c); c.constraints = { horizontal: 'SCALE', vertical: 'SCALE' }; });
  lf.remove(); brand.appendChild(mark); mark.x = 40; mark.y = 60;
  mark.description = 'OnTumMai logo: ยายแว่นดำ (granny in pixel shades); the red "?" = โอนทำไม?, stop and ask before transferring.';
  const tile = figma.createComponent(); tile.name = 'brand/app-icon'; tile.resize(120, 120); tile.cornerRadius = 30;
  tile.fills = [{ type: 'GRADIENT_LINEAR', gradientTransform: [[1, 1, -0.5], [-1, 1, 0.5]], gradientStops: [{ position: 0, color: { r: 0.231, g: 0.482, b: 1, a: 1 } }, { position: 1, color: { r: 0.082, g: 0.275, b: 0.851, a: 1 } }] }];
  const inst = mark.createInstance(); tile.appendChild(inst); inst.resize(150, 150); inst.x = 60 - 56 * 1.5; inst.y = 60 - 53 * 1.5; tile.clipsContent = true; inst.constraints = { horizontal: 'SCALE', vertical: 'SCALE' };
  brand.appendChild(tile); tile.x = 160; tile.y = 40; brand.resizeWithoutConstraints(320, 200);
  APP_ICON = tile;
  return { right: x0 + section.width };
}

// ------------------------------------------------------------------ 4. components
const C = {}, P = {}; // components, property keys
function sectionAt(name, x) { const s = figma.createSection(); s.name = name; s.x = x; s.y = 0; return s; }
function placer(section) { let y = 60; return n => { section.appendChild(n); n.x = 40; n.y = y; y += n.height + 48; section.resizeWithoutConstraints(Math.max(section.width, n.width + 80), y); }; }
function grid(set, dir) { set.layoutMode = dir || 'HORIZONTAL'; set.itemSpacing = 20; pad(set, 20); set.primaryAxisSizingMode = 'AUTO'; set.counterAxisSizingMode = 'AUTO'; }
const trans = { type: 'SMART_ANIMATE', easing: { type: 'EASE_OUT' }, duration: 0.2 };
const toggleTo = id => [{ trigger: { type: 'ON_CLICK' }, actions: [{ type: 'NODE', destinationId: id, navigation: 'CHANGE_TO', transition: trans, preserveScrollPosition: false }] }];
function chipFrame(size) { const c = figma.createFrame(); c.name = 'IconChip'; c.layoutMode = 'HORIZONTAL'; c.primaryAxisAlignItems = 'CENTER'; c.counterAxisAlignItems = 'CENTER'; c.primaryAxisSizingMode = 'FIXED'; c.counterAxisSizingMode = 'FIXED'; c.resize(size, size); radius(c, R.chip); fill(c, V.surfaceV); return c; }

async function createComponentsA(x) {
  const section = sectionAt('UI components', x); const place = placer(section);
  // Button
  const vs = [];
  for (const kind of ['Primary', 'Outline', 'Tonal', 'Text']) {
    const b = figma.createComponent(); b.name = 'Kind=' + kind; b.layoutMode = 'HORIZONTAL'; b.primaryAxisAlignItems = 'CENTER'; b.counterAxisAlignItems = 'CENTER';
    b.itemSpacing = 10; b.paddingLeft = b.paddingRight = 24; b.primaryAxisSizingMode = 'FIXED'; b.counterAxisSizingMode = 'AUTO'; b.resize(320, 56); b.minHeight = 56; radius(b, R.pill);
    const fg = kind === 'Primary' ? V.onPrimary : kind === 'Tonal' ? V.onPrimaryC : V.primary;
    fill(b, kind === 'Primary' ? V.primary : kind === 'Tonal' ? V.primaryC : null);
    if (kind === 'Outline') { b.strokes = [paint(V.primary)]; b.strokeWeight = 1.5; }
    const ic = icon('search', fg, 22); ic.name = 'Icon'; b.appendChild(ic);
    const t = await text('ตรวจสอบเลย', 'labelL', fg); t.name = 'Label'; b.appendChild(t); vs.push(b);
  }
  C.button = figma.combineAsVariants(vs, section); C.button.name = 'Button'; grid(C.button, 'VERTICAL');
  P.bLabel = C.button.addComponentProperty('Label', 'TEXT', 'ตรวจสอบเลย');
  P.bIcon = C.button.addComponentProperty('Icon', 'INSTANCE_SWAP', ICON.search.id);
  P.bShow = C.button.addComponentProperty('Show icon', 'BOOLEAN', true);
  for (const v of C.button.children) { v.findOne(n => n.name === 'Label').componentPropertyReferences = { characters: P.bLabel }; v.findOne(n => n.name === 'Icon').componentPropertyReferences = { mainComponent: P.bIcon, visible: P.bShow }; }
  C.button.description = 'Big rounded button (min 56 dp, label always visible). Primary = the one main action per screen.';
  place(C.button);
  // IconButton
  const ib = figma.createComponent(); ib.name = 'IconButton'; ib.layoutMode = 'HORIZONTAL'; ib.primaryAxisAlignItems = 'CENTER'; ib.counterAxisAlignItems = 'CENTER'; ib.primaryAxisSizingMode = 'FIXED'; ib.counterAxisSizingMode = 'FIXED'; ib.resize(44, 44); ib.cornerRadius = 22; fill(ib, V.surface);
  const ibi = icon('arrow_back', V.on, 24); ibi.name = 'Icon'; ib.appendChild(ibi);
  P.ibIcon = ib.addComponentProperty('Icon', 'INSTANCE_SWAP', ICON.arrow_back.id); ibi.componentPropertyReferences = { mainComponent: P.ibIcon };
  C.iconBtn = ib; place(ib);
  // AppBar
  const ab = figma.createComponent(); ab.name = 'AppBar'; ab.layoutMode = 'HORIZONTAL'; ab.counterAxisAlignItems = 'CENTER'; ab.itemSpacing = 12; pad(ab, 8, 16); ab.primaryAxisSizingMode = 'FIXED'; ab.counterAxisSizingMode = 'AUTO'; ab.resize(W, 60); fill(ab, null);
  const back = ib.createInstance(); back.name = 'Back'; ab.appendChild(back);
  const at = await text('ผลการตรวจข้อความ', 'titleM', V.on); at.name = 'Title'; ab.appendChild(at); at.layoutSizingHorizontal = 'FILL';
  const act = ib.createInstance(); act.name = 'Action'; act.setProperties({ [P.ibIcon]: ICON.close.id }); ab.appendChild(act);
  P.abTitle = ab.addComponentProperty('Title', 'TEXT', 'ผลการตรวจข้อความ'); P.abAction = ab.addComponentProperty('Show action', 'BOOLEAN', true);
  at.componentPropertyReferences = { characters: P.abTitle }; act.componentPropertyReferences = { visible: P.abAction };
  C.appBar = ab; place(ab);
  // ListRow
  const lr = figma.createComponent(); lr.name = 'ListRow'; lr.layoutMode = 'HORIZONTAL'; lr.counterAxisAlignItems = 'CENTER'; lr.itemSpacing = 14; pad(lr, 14, 12, 14, 16);
  lr.primaryAxisSizingMode = 'FIXED'; lr.counterAxisSizingMode = 'AUTO'; lr.resize(371, 72); fill(lr, V.surface); radius(lr, R.row);
  const ch = chipFrame(40); const lri = icon('link', V.primary, 22); lri.name = 'Icon'; ch.appendChild(lri); lr.appendChild(ch);
  const col = al('VERTICAL', 'Text');
  const lt = await text('ลิงก์', 'titleS', V.on); lt.name = 'Title'; col.appendChild(lt);
  const ls = await text('เว็บที่ถูกส่งมา', 'bodyS', V.onV); ls.name = 'Subtitle'; col.appendChild(ls);
  lr.appendChild(col); col.layoutSizingHorizontal = 'FILL'; for (const t of [lt, ls]) { t.layoutSizingHorizontal = 'FILL'; t.textAutoResize = 'HEIGHT'; }
  const chev = icon('chevron_right', V.onV, 24); chev.name = 'Chevron'; lr.appendChild(chev);
  P.lrTitle = lr.addComponentProperty('Title', 'TEXT', 'ลิงก์'); P.lrSub = lr.addComponentProperty('Subtitle', 'TEXT', 'เว็บที่ถูกส่งมา');
  P.lrIcon = lr.addComponentProperty('Icon', 'INSTANCE_SWAP', ICON.link.id); P.lrShowSub = lr.addComponentProperty('Show subtitle', 'BOOLEAN', true); P.lrChev = lr.addComponentProperty('Show chevron', 'BOOLEAN', true);
  lt.componentPropertyReferences = { characters: P.lrTitle }; ls.componentPropertyReferences = { characters: P.lrSub, visible: P.lrShowSub };
  lri.componentPropertyReferences = { mainComponent: P.lrIcon }; chev.componentPropertyReferences = { visible: P.lrChev };
  C.listRow = lr; place(lr);
  // Chip (interactive)
  const chips = [];
  for (const sel of [false, true]) {
    const c = figma.createComponent(); c.name = 'Selected=' + sel; c.layoutMode = 'HORIZONTAL'; c.counterAxisAlignItems = 'CENTER'; c.itemSpacing = 6; pad(c, 10, 16);
    c.primaryAxisSizingMode = 'AUTO'; c.counterAxisSizingMode = 'AUTO'; radius(c, R.pill); fill(c, sel ? V.primary : V.surface);
    if (!sel) { c.strokes = [paint(V.outlineV)]; c.strokeWeight = 1; }
    const dot = figma.createEllipse(); dot.name = 'Dot'; dot.resize(8, 8); fill(dot, V.danger); c.appendChild(dot);
    const t = await text('ทั้งหมด 4', 'labelM', sel ? V.onPrimary : V.on); t.name = 'Label'; c.appendChild(t); chips.push(c);
  }
  C.chip = figma.combineAsVariants(chips, section); C.chip.name = 'Chip'; grid(C.chip);
  P.chLabel = C.chip.addComponentProperty('Label', 'TEXT', 'ทั้งหมด 4'); P.chDot = C.chip.addComponentProperty('Show dot', 'BOOLEAN', false);
  for (const v of C.chip.children) { v.findOne(n => n.name === 'Label').componentPropertyReferences = { characters: P.chLabel }; v.findOne(n => n.name === 'Dot').componentPropertyReferences = { visible: P.chDot }; }
  place(C.chip);
  // RiskBadge
  const badges = [];
  for (const [lvl, label, c, cc, oc] of [['Danger', 'อันตราย', V.danger, V.dangerC, V.onDangerC], ['Warning', 'น่าสงสัย', V.warn, V.warnC, V.onWarnC], ['Safe', 'ความเสี่ยงต่ำ', V.safe, V.safeC, V.onSafeC]]) {
    const b = figma.createComponent(); b.name = 'Level=' + lvl; b.layoutMode = 'HORIZONTAL'; b.counterAxisAlignItems = 'CENTER'; b.itemSpacing = 6; pad(b, 6, 14);
    b.primaryAxisSizingMode = 'AUTO'; b.counterAxisSizingMode = 'AUTO'; radius(b, R.pill); fill(b, cc);
    const d = figma.createEllipse(); d.name = 'Dot'; d.resize(8, 8); fill(d, c); b.appendChild(d);
    const t = await text(label, 'labelM', oc); t.name = 'Label'; b.appendChild(t); badges.push(b);
  }
  C.badge = figma.combineAsVariants(badges, section); C.badge.name = 'RiskBadge'; grid(C.badge);
  C.badge.description = 'Risk colours only mean risk (never decoration); a label always goes with the colour.';
  place(C.badge);
  // Switch (interactive)
  const sws = [];
  for (const on of [false, true]) {
    const s = figma.createComponent(); s.name = 'On=' + on; s.resize(52, 32); s.cornerRadius = 16; fill(s, on ? V.primary : V.surfaceV); s.strokes = [paint(on ? V.primary : V.outline)]; s.strokeWeight = 2;
    const k = figma.createEllipse(); k.name = 'Knob'; const d = on ? 24 : 16; k.resize(d, d); k.x = on ? 52 - 4 - d : 8; k.y = (32 - d) / 2; fill(k, on ? V.onPrimary : V.outline); s.appendChild(k); sws.push(s);
  }
  C.sw = figma.combineAsVariants(sws, section); C.sw.name = 'Switch'; grid(C.sw); place(C.sw);
  for (const [set, a, b] of [[C.sw, 'On=false', 'On=true'], [C.chip, 'Selected=false', 'Selected=true']]) {
    const va = variant(set, a), vb = variant(set, b); await va.setReactionsAsync(toggleTo(vb.id)); await vb.setReactionsAsync(toggleTo(va.id));
  }
  return x + section.width + 80;
}

async function createComponentsB(x) {
  const section = sectionAt('UI components 2', x); const place = placer(section);
  // TabBar
  const tabs = [['Home', 'หน้าหลัก', 'home'], ['History', 'ประวัติ', 'history'], ['Settings', 'ตั้งค่า', 'settings']];
  const tv = [];
  for (const [sel] of tabs) {
    const bar = figma.createComponent(); bar.name = 'Selected=' + sel; bar.layoutMode = 'HORIZONTAL'; bar.counterAxisAlignItems = 'CENTER'; bar.itemSpacing = 6; pad(bar, 8);
    bar.primaryAxisSizingMode = 'FIXED'; bar.counterAxisSizingMode = 'AUTO'; bar.resize(379, 64); bar.cornerRadius = 36; fill(bar, V.surface); await bar.setEffectStyleIdAsync(FLOAT.id);
    for (const [k, label, ic] of tabs) {
      const on = k === sel; const item = al('HORIZONTAL', 'Tab/' + k, 8); item.primaryAxisAlignItems = 'CENTER'; item.counterAxisAlignItems = 'CENTER'; pad(item, 12, 16); item.cornerRadius = 28;
      if (on) fill(item, V.primary);
      item.appendChild(icon(ic, on ? V.onPrimary : V.onV, 24)); if (on) item.appendChild(await text(label, 'labelM', V.onPrimary));
      bar.appendChild(item); item.layoutSizingHorizontal = 'FILL';
    }
    tv.push(bar);
  }
  C.tabBar = figma.combineAsVariants(tv, section); C.tabBar.name = 'TabBar'; grid(C.tabBar, 'VERTICAL');
  C.tabBar.description = 'Floating pill tab bar. Selected tab = blue pill with label; others icon-only with a content description.';
  place(C.tabBar);
  // CheckRow
  const crs = [];
  for (const done of [true, false]) {
    const r = figma.createComponent(); r.name = 'Done=' + done; r.layoutMode = 'HORIZONTAL'; r.counterAxisAlignItems = 'CENTER'; r.itemSpacing = 12; r.paddingTop = r.paddingBottom = 6;
    r.primaryAxisSizingMode = 'FIXED'; r.counterAxisSizingMode = 'AUTO'; r.resize(335, 52); fill(r, null);
    const ch = chipFrame(40); const ci = icon('shield', V.onV, 22); ci.name = 'Icon'; ch.appendChild(ci); r.appendChild(ch);
    const col = al('VERTICAL', 'Text');
    const t = await text('ตัวช่วยฟังสาย', 'titleS', V.on); t.name = 'Title'; col.appendChild(t);
    const s = await text(done ? 'ทำงานอยู่' : 'ยังไม่ทำงาน', 'bodyS', V.onV); s.name = 'Subtitle'; col.appendChild(s);
    r.appendChild(col); col.layoutSizingHorizontal = 'FILL'; for (const x2 of [t, s]) { x2.layoutSizingHorizontal = 'FILL'; x2.textAutoResize = 'HEIGHT'; }
    const mark = icon(done ? 'check_circle' : 'radio_button_unchecked', done ? V.safe : V.outline, 24); mark.name = 'Status'; r.appendChild(mark); crs.push(r);
  }
  C.check = figma.combineAsVariants(crs, section); C.check.name = 'CheckRow'; grid(C.check, 'VERTICAL');
  P.crTitle = C.check.addComponentProperty('Title', 'TEXT', 'ตัวช่วยฟังสาย'); P.crSub = C.check.addComponentProperty('Subtitle', 'TEXT', 'ทำงานอยู่'); P.crIcon = C.check.addComponentProperty('Icon', 'INSTANCE_SWAP', ICON.shield.id);
  for (const v of C.check.children) { v.findOne(n => n.name === 'Title').componentPropertyReferences = { characters: P.crTitle }; v.findOne(n => n.name === 'Subtitle').componentPropertyReferences = { characters: P.crSub }; v.findOne(n => n.name === 'Icon').componentPropertyReferences = { mainComponent: P.crIcon }; }
  place(C.check);
  // ChoiceTile (interactive)
  const cts = [];
  for (const sel of [false, true]) {
    const c = figma.createComponent(); c.name = 'Selected=' + sel; c.layoutMode = 'VERTICAL'; c.primaryAxisAlignItems = 'CENTER'; c.counterAxisAlignItems = 'CENTER'; c.itemSpacing = 6; c.paddingTop = c.paddingBottom = 14;
    c.primaryAxisSizingMode = 'AUTO'; c.counterAxisSizingMode = 'FIXED'; c.resize(105, 86); radius(c, R.row); fill(c, sel ? V.primary : V.surfaceV);
    const ic = icon('brightness_auto', sel ? V.onPrimary : V.on, 24); ic.name = 'Icon'; c.appendChild(ic);
    const t = await text('ตามเครื่อง', 'labelM', sel ? V.onPrimary : V.on); t.name = 'Label'; c.appendChild(t); cts.push(c);
  }
  C.choice = figma.combineAsVariants(cts, section); C.choice.name = 'ChoiceTile'; grid(C.choice);
  P.ctLabel = C.choice.addComponentProperty('Label', 'TEXT', 'ตามเครื่อง'); P.ctIcon = C.choice.addComponentProperty('Icon', 'INSTANCE_SWAP', ICON.brightness_auto.id);
  for (const v of C.choice.children) { v.findOne(n => n.name === 'Label').componentPropertyReferences = { characters: P.ctLabel }; v.findOne(n => n.name === 'Icon').componentPropertyReferences = { mainComponent: P.ctIcon }; }
  place(C.choice);
  await variant(C.choice, 'Selected=false').setReactionsAsync(toggleTo(variant(C.choice, 'Selected=true').id));
  // Gauge
  const gvs = [];
  for (const [lvl, score, c] of [['Danger', 100, V.danger], ['Warning', 30, V.warn], ['Safe', 0, V.safe]]) {
    const g = figma.createComponent(); g.name = 'Level=' + lvl; g.resize(230, 200); fill(g, null); g.clipsContent = false;
    const S = 0.75 * Math.PI, E = 2.25 * Math.PI, endA = S + (E - S) * Math.max(score, 0.5) / 100;
    const track = figma.createEllipse(); track.name = 'Track'; track.resize(190, 190); track.x = 20; track.y = 8; fill(track, V.surfaceV); track.arcData = { startingAngle: S, endingAngle: E, innerRadius: 0.9 }; g.appendChild(track);
    const prog = figma.createEllipse(); prog.name = 'Progress'; prog.resize(190, 190); prog.x = 20; prog.y = 8; fill(prog, c); prog.arcData = { startingAngle: S, endingAngle: endA, innerRadius: 0.9 }; g.appendChild(prog);
    const knob = figma.createEllipse(); knob.name = 'Knob'; knob.resize(18, 18); knob.x = 115 + 90.25 * Math.cos(endA) - 9; knob.y = 103 + 90.25 * Math.sin(endA) - 9; knob.fills = [WHITE]; knob.strokes = [paint(c)]; knob.strokeWeight = 4; g.appendChild(knob);
    const row = al('HORIZONTAL', 'Score', 2); row.counterAxisAlignItems = 'BASELINE';
    const num = await text(String(score), 'display', V.on); num.name = 'Value'; row.appendChild(num); row.appendChild(await text('/100', 'bodyM', V.onV));
    g.appendChild(row); row.x = 115 - row.width / 2; row.y = 99 - row.height / 2;
    const lab = await text('คะแนนความเสี่ยง', 'bodyS', V.onV); g.appendChild(lab); lab.x = 115 - lab.width / 2; lab.y = 174; gvs.push(g);
  }
  C.gauge = figma.combineAsVariants(gvs, section); C.gauge.name = 'Gauge'; grid(C.gauge, 'VERTICAL');
  C.gauge.description = 'Risk score arc (270°); colour = risk level. In the app it counts up from 0.';
  place(C.gauge);
  // ScoreRing
  const srs = [];
  for (const [lvl, score, c] of [['Danger', 100, V.danger], ['Warning', 30, V.warn], ['Safe', 10, V.safe]]) {
    const s = figma.createComponent(); s.name = 'Level=' + lvl; s.resize(52, 52); fill(s, null);
    const tr = figma.createEllipse(); tr.resize(52, 52); fill(tr, V.surfaceV); tr.arcData = { startingAngle: 0, endingAngle: 2 * Math.PI, innerRadius: 0.84 }; s.appendChild(tr);
    const pr = figma.createEllipse(); pr.resize(52, 52); fill(pr, c); pr.arcData = { startingAngle: -Math.PI / 2, endingAngle: -Math.PI / 2 + 2 * Math.PI * score / 100, innerRadius: 0.84 }; s.appendChild(pr);
    const n = await text(String(score), 'labelL', V.on); s.appendChild(n); n.x = 26 - n.width / 2; n.y = 26 - n.height / 2; srs.push(s);
  }
  C.ring = figma.combineAsVariants(srs, section); C.ring.name = 'ScoreRing'; grid(C.ring); place(C.ring);
  // HistoryItem
  const his = [];
  for (const [lvl, kind, prev, time] of [['Danger', 'ข้อความ', 'ติดต่อจากสถานีตำรวจ บัญชีของท่านพัวพันคดีฟอกเงิน ต้องโอนเงินไปบั…', 'เมื่อสักครู่'], ['Warning', 'ลิงก์', 'bit.ly/3xYz9', '1 ชั่วโมงที่แล้ว'], ['Safe', 'เบอร์โทร', '•••-•••-678', '2 ชั่วโมงที่แล้ว']]) {
    const h = figma.createComponent(); h.name = 'Level=' + lvl; h.layoutMode = 'HORIZONTAL'; h.counterAxisAlignItems = 'CENTER'; h.itemSpacing = 12; pad(h, 14, 10, 14, 14);
    h.primaryAxisSizingMode = 'FIXED'; h.counterAxisSizingMode = 'AUTO'; h.resize(371, 96); fill(h, V.surface); radius(h, R.row);
    h.appendChild(variant(C.ring, 'Level=' + lvl).createInstance());
    const col = al('VERTICAL', 'Text', 4); const top = al('HORIZONTAL', 'Meta', 8); top.counterAxisAlignItems = 'CENTER';
    top.appendChild(variant(C.badge, 'Level=' + lvl).createInstance()); top.appendChild(await text(kind, 'labelS', V.onV)); col.appendChild(top);
    const p = await text(prev, 'bodyM', V.on); p.name = 'Preview'; col.appendChild(p);
    col.appendChild(await text(time, 'labelS', V.onV));
    h.appendChild(col); col.layoutSizingHorizontal = 'FILL'; p.layoutSizingHorizontal = 'FILL'; p.textAutoResize = 'HEIGHT'; p.maxLines = 2; p.textTruncation = 'ENDING';
    h.appendChild(icon('chevron_right', V.onV, 24)); his.push(h);
  }
  C.history = figma.combineAsVariants(his, section); C.history.name = 'HistoryItem'; grid(C.history, 'VERTICAL'); place(C.history);
  // TextField
  const tf = figma.createComponent(); tf.name = 'TextField'; tf.layoutMode = 'VERTICAL'; tf.itemSpacing = 4; pad(tf, 14, 16); tf.primaryAxisSizingMode = 'AUTO'; tf.counterAxisSizingMode = 'FIXED'; tf.resize(371, 64); fill(tf, V.surface); radius(tf, R.row);
  const tfl = await text('ข้อความที่ได้รับ', 'labelS', V.onV); tf.appendChild(tfl);
  const tfv = await text('วางหรือพิมพ์ข้อความที่นี่', 'bodyM', V.on); tf.appendChild(tfv); tfv.layoutSizingHorizontal = 'FILL'; tfv.textAutoResize = 'HEIGHT';
  P.tfLabel = tf.addComponentProperty('Label', 'TEXT', 'ข้อความที่ได้รับ'); P.tfValue = tf.addComponentProperty('Value', 'TEXT', 'วางหรือพิมพ์ข้อความที่นี่');
  tfl.componentPropertyReferences = { characters: P.tfLabel }; tfv.componentPropertyReferences = { characters: P.tfValue };
  C.field = tf; place(tf);
  // StopCallout
  const co = figma.createComponent(); co.name = 'StopCallout'; co.layoutMode = 'HORIZONTAL'; co.counterAxisAlignItems = 'CENTER'; co.itemSpacing = 12; pad(co, 16);
  co.primaryAxisSizingMode = 'FIXED'; co.counterAxisSizingMode = 'AUTO'; co.resize(371, 80); fill(co, V.dangerC); radius(co, R.row);
  const cc = chipFrame(40); cc.cornerRadius = 20; fill(cc, V.danger); cc.appendChild(icon('block', V.onPrimary, 22)); co.appendChild(cc);
  const ccol = al('VERTICAL', 'Text');
  const cot = await text('หยุด! อย่าทำตามข้อความนี้', 'titleS', V.onDangerC); ccol.appendChild(cot);
  const cob = await text('อย่าโอนเงิน กดลิงก์ หรือบอกรหัสใด ๆ', 'bodyS', V.onDangerC); ccol.appendChild(cob);
  co.appendChild(ccol); ccol.layoutSizingHorizontal = 'FILL'; for (const t of [cot, cob]) { t.layoutSizingHorizontal = 'FILL'; t.textAutoResize = 'HEIGHT'; }
  C.callout = co; place(co);
  // StepProgress
  const sps = [];
  for (let step = 1; step <= 4; step++) {
    const sp = figma.createComponent(); sp.name = 'Step=' + step; sp.layoutMode = 'HORIZONTAL'; sp.itemSpacing = 6; sp.primaryAxisSizingMode = 'FIXED'; sp.counterAxisSizingMode = 'AUTO'; sp.resize(371, 6); fill(sp, null);
    for (let i = 1; i <= 4; i++) { const seg = figma.createFrame(); seg.name = 'Segment'; seg.resize(80, 6); seg.cornerRadius = 3; fill(seg, i <= step ? V.primary : V.surfaceV); sp.appendChild(seg); seg.layoutSizingHorizontal = 'FILL'; }
    sps.push(sp);
  }
  C.steps = figma.combineAsVariants(sps, section); C.steps.name = 'StepProgress'; grid(C.steps, 'VERTICAL'); place(C.steps);
}

// ------------------------------------------------------------------ 5. screen building blocks
const btn = (kind, label, ic) => { const b = variant(C.button, 'Kind=' + kind).createInstance(); const p = { [P.bLabel]: label, [P.bShow]: !!ic }; if (ic) p[P.bIcon] = ICON[ic].id; b.setProperties(p); b.name = 'Button/' + label; return b; };
const row = (title, sub, ic, chevron) => { const r = C.listRow.createInstance(); r.setProperties({ [P.lrTitle]: title, [P.lrSub]: sub || '', [P.lrShowSub]: !!sub, [P.lrIcon]: ICON[ic].id, [P.lrChev]: chevron !== false }); r.name = 'Row/' + title; return r; };
const appBar = (title, action) => { const a = C.appBar.createInstance(); a.setProperties({ [P.abTitle]: title, [P.abAction]: !!action }); a.name = 'AppBar'; return a; };
const check = (done, title, sub, ic) => { const r = variant(C.check, 'Done=' + done).createInstance(); r.setProperties({ [P.crTitle]: title, [P.crSub]: sub, [P.crIcon]: ICON[ic].id }); return r; };
const chip = (label, sel, dotColor) => { const c = variant(C.chip, 'Selected=' + sel).createInstance(); c.setProperties({ [P.chLabel]: label, [P.chDot]: !!dotColor }); if (dotColor) { const d = c.findOne(n => n.name === 'Dot'); if (d) d.fills = [paint(dotColor)]; } return c; };
function screen(name, x, y, opts) {
  opts = opts || {};
  const s = figma.createFrame(); s.name = name; s.resize(W, H); s.x = x; s.y = y; fill(s, opts.bg || V.bg); s.clipsContent = true;
  s.layoutMode = 'VERTICAL'; s.primaryAxisSizingMode = 'FIXED'; s.counterAxisSizingMode = 'FIXED'; s.paddingTop = 28;
  if (opts.scroll) s.overflowDirection = 'VERTICAL';
  return s;
}
function body(parent, gap, bottom) { const b = al('VERTICAL', 'Content', gap === undefined ? 14 : gap); b.paddingLeft = b.paddingRight = 20; b.paddingTop = 8; b.paddingBottom = bottom || 24; add(parent, b); return b; }
function card(name, gap, p) { const c = al('VERTICAL', name, gap === undefined ? 12 : gap); pad(c, p || 18); fill(c, V.surface); radius(c, R.card); return c; }
function tabBar(s, sel) { const t = variant(C.tabBar, 'Selected=' + sel).createInstance(); t.name = 'TabBar'; s.appendChild(t); t.layoutPositioning = 'ABSOLUTE'; t.x = 16; t.y = H - 64 - 18; t.constraints = { horizontal: 'CENTER', vertical: 'MAX' }; s.numberOfFixedChildren = 1; return t; }
const tabItem = (bar, k) => bar.findOne(n => n.name === 'Tab/' + k);
function circle(size, color, children) { const c = al('HORIZONTAL', 'Circle'); c.primaryAxisAlignItems = 'CENTER'; c.counterAxisAlignItems = 'CENTER'; c.primaryAxisSizingMode = 'FIXED'; c.counterAxisSizingMode = 'FIXED'; c.resize(size, size); c.cornerRadius = size / 2; if (color) fill(c, color); for (const k of children || []) c.appendChild(k); return c; }
async function statusLine(ok, label, color) { const l = al('HORIZONTAL', 'Status', 8); l.counterAxisAlignItems = 'CENTER'; const d = figma.createEllipse(); d.resize(8, 8); fill(d, color || (ok ? V.safe : V.warn)); l.appendChild(d); l.appendChild(await text(label, 'bodyM', V.onV)); return l; }
async function toggleRow(title, sub, on) { const r = al('HORIZONTAL', 'Toggle/' + title, 12); r.counterAxisAlignItems = 'CENTER'; r.paddingTop = r.paddingBottom = 6; const t = al('VERTICAL', 'Text'); t.appendChild(await text(title, 'titleS', V.on)); t.appendChild(await text(sub, 'bodyS', V.onV)); r.appendChild(t); t.layoutGrow = 1; r.appendChild(variant(C.sw, 'On=' + on).createInstance()); return r; }
async function stepHeader(n, title, done) { const r = al('HORIZONTAL', 'StepHeader', 10); r.counterAxisAlignItems = 'CENTER'; r.paddingTop = 8; r.appendChild(circle(28, done ? V.primary : V.primaryC, [await text(String(n), 'labelM', done ? V.onPrimary : V.onPrimaryC)])); r.appendChild(await text(title, 'titleM', V.on)); return r; }

// ------------------------------------------------------------------ 6. screens
const S = {}, HOT = {};
async function buildScreens() {
  const col = i => i * 480, ROW = [0, 1100, 2200, 3300, 4400];
  // 01 Splash
  const sp = screen('01 · Splash', col(0), ROW[0]); sp.primaryAxisAlignItems = 'CENTER'; sp.counterAxisAlignItems = 'CENTER'; sp.itemSpacing = 12; sp.paddingBottom = 40;
  const logo = figma.createFrame(); logo.name = 'Logo'; logo.resize(190, 190); logo.fills = [];
  const arc = figma.createEllipse(); arc.resize(190, 190); fill(arc, V.primary); arc.arcData = { startingAngle: -1.6, endingAngle: -0.55, innerRadius: 0.97 }; logo.appendChild(arc);
  const ai = APP_ICON.createInstance(); ai.resize(140, 140); ai.x = 25; ai.y = 25; logo.appendChild(ai); sp.appendChild(logo);
  sp.appendChild(await text('OnTumMai', 'display', V.on)); sp.appendChild(await text('ผู้ช่วยรู้ทันมิจฉาชีพ สำหรับคุณและครอบครัว', 'bodyL', V.onV));
  const gap = figma.createFrame(); gap.resize(10, 120); gap.fills = []; sp.appendChild(gap);
  const bar = figma.createFrame(); bar.name = 'Progress'; bar.resize(260, 8); bar.cornerRadius = 4; fill(bar, V.surfaceV); const bi = figma.createRectangle(); bi.resize(170, 8); bi.cornerRadius = 4; fill(bi, V.primary); bar.appendChild(bi); sp.appendChild(bar);
  sp.appendChild(await text('กำลังเตรียมฐานข้อมูลกลโกง…', 'bodyS', V.onV));
  S.splash = sp;

  // 02 Home
  const home = screen('02 · Home', col(1), ROW[0], { scroll: true }); const hb = body(home, 14, 110);
  const head = al('HORIZONTAL', 'Header'); head.counterAxisAlignItems = 'CENTER'; const brand = await text('OnTumMai', 'headM', V.on); head.appendChild(brand); brand.layoutGrow = 1;
  const gear = C.iconBtn.createInstance(); gear.setProperties({ [P.ibIcon]: ICON.settings.id }); gear.name = 'Settings button'; head.appendChild(gear); add(hb, head); HOT.gear = gear;
  const dial = card('SpeakDial', 14); dial.counterAxisAlignItems = 'CENTER';
  const d = figma.createFrame(); d.name = 'Dial'; d.resize(210, 210); d.fills = [];
  const t1 = figma.createEllipse(); t1.resize(210, 210); fill(t1, V.surfaceV); t1.arcData = { startingAngle: 0.75 * Math.PI, endingAngle: 2.25 * Math.PI, innerRadius: 0.93 }; d.appendChild(t1);
  const t2 = figma.createEllipse(); t2.resize(210, 210); fill(t2, V.primary); t2.arcData = { startingAngle: 0.75 * Math.PI, endingAngle: 1.75 * Math.PI, innerRadius: 0.93 }; d.appendChild(t2);
  const mic = al('VERTICAL', 'Mic button', 2); mic.primaryAxisAlignItems = 'CENTER'; mic.counterAxisAlignItems = 'CENTER'; mic.primaryAxisSizingMode = 'FIXED'; mic.counterAxisSizingMode = 'FIXED'; mic.resize(140, 140); mic.cornerRadius = 70; fill(mic, V.primaryC);
  mic.appendChild(icon('mic', V.primary, 36)); mic.appendChild(await text('แตะแล้วพูด', 'labelL', V.onPrimaryC)); d.appendChild(mic); mic.x = 35; mic.y = 35; HOT.mic = mic;
  dial.appendChild(d);
  const hint = await text('พูดหรือวางข้อความที่ได้รับ เพื่อตรวจว่าเป็นมิจฉาชีพไหม', 'bodyM', V.onV, 320); hint.textAlignHorizontal = 'CENTER'; add(dial, hint);
  HOT.type = add(dial, btn('Primary', 'พิมพ์หรือวางข้อความ', 'edit')); add(hb, dial);
  add(hb, await text('ตรวจอย่างอื่น', 'titleM', V.on));
  HOT.rowLink = add(hb, row('ลิงก์', 'เว็บที่ถูกส่งมา', 'link')); HOT.rowPhone = add(hb, row('เบอร์โทร', 'เบอร์ที่โทรเข้ามา', 'call')); HOT.rowTx = add(hb, row('ก่อนโอนเงิน', 'ตอบ 3 ข้อ รู้ทันที', 'payments'));
  const rh = al('HORIZONTAL', 'Recent header'); rh.counterAxisAlignItems = 'CENTER'; const rt = await text('ล่าสุด', 'titleM', V.on); rh.appendChild(rt); rt.layoutGrow = 1;
  HOT.seeAll = await text('ดูทั้งหมด', 'labelM', V.primary); rh.appendChild(HOT.seeAll); add(hb, rh);
  HOT.recent = add(hb, variant(C.history, 'Level=Danger').createInstance());
  add(hb, await text('การป้องกัน', 'titleM', V.on));
  HOT.rowGuard = add(hb, row('ป้องกันสายโทร', 'ยังไม่เปิด', 'shield')); HOT.rowApps = add(hb, row('ตรวจแอปในเครื่อง', 'หาแอปควบคุมเครื่องและแอปปลอม', 'app_shortcut'));
  HOT.rowCare = add(hb, row('ผู้ดูแล', 'ลูกสาว สมใจ', 'family_restroom'));
  HOT.rowScammed = add(hb, row('โดนหลอกแล้ว ทำอย่างไร', 'ทำตามทีละขั้น เพื่อมีโอกาสได้เงินคืน', 'healing'));
  add(hb, row('สายด่วน 1441', 'โดนหลอกหรือไม่แน่ใจ โทรได้ 24 ชม.', 'support_agent'));
  HOT.homeTabs = tabBar(home, 'Home'); S.home = home;

  // 03 Check message
  const chk = screen('03 · Check message', col(2), ROW[0]); add(chk, appBar('ตรวจข้อความ', false)); const cb = body(chk);
  const field = card('Message field', 6, 16); field.minHeight = 170; field.appendChild(await text('ข้อความที่ได้รับ', 'labelS', V.onV));
  add(field, await text('ติดต่อจากสถานีตำรวจ บัญชีของท่านพัวพันคดีฟอกเงิน ต้องโอนเงินไปบัญชีปลอดภัยเพื่อตรวจสอบ ห้ามวางสาย ห้ามบอกใคร', 'bodyL', V.on, 330)); add(cb, field);
  const pair = al('HORIZONTAL', 'Input actions', 12); add(pair, btn('Outline', 'วางข้อความ', 'content_paste')); add(pair, btn('Outline', 'พูด', 'mic')); add(cb, pair);
  HOT.analyze = add(cb, btn('Primary', 'ตรวจสอบเลย', 'search'));
  add(cb, await text('ลองตัวอย่าง', 'titleS', V.onV));
  const ex = al('HORIZONTAL', 'Examples', 8); ex.layoutWrap = 'WRAP'; ex.counterAxisSpacing = 8;
  ex.appendChild(chip('ตัวอย่าง: อ้างเป็นตำรวจ', true)); ex.appendChild(chip('ตัวอย่าง: พัสดุ', false)); ex.appendChild(chip('ตัวอย่าง: ข้อความปกติ', false)); add(cb, ex);
  S.check = chk;

  // 04 Analyzing
  const an = screen('04 · Analyzing', col(3), ROW[0]); add(an, appBar('ตรวจข้อความ', false)); const ab = body(an, 10); ab.primaryAxisAlignItems = 'CENTER'; ab.counterAxisAlignItems = 'CENTER'; ab.paddingTop = 150;
  const orb = figma.createFrame(); orb.name = 'Brand orb'; orb.resize(170, 170); orb.fills = [];
  const r1 = figma.createEllipse(); r1.resize(170, 170); fill(r1, V.primary); r1.arcData = { startingAngle: 0.1, endingAngle: 1.5, innerRadius: 0.95 }; orb.appendChild(r1);
  const dk = figma.createEllipse(); dk.resize(132, 132); dk.x = 19; dk.y = 19; dk.fills = [{ type: 'SOLID', color: hex('#0A1838') }]; orb.appendChild(dk);
  const ai2 = APP_ICON.createInstance(); ai2.resize(92, 92); ai2.x = 39; ai2.y = 39; orb.appendChild(ai2); ab.appendChild(orb);
  ab.appendChild(await text('กำลังตรวจสอบ…', 'titleL', V.on));
  const cap = await text('ตรวจคำอันตราย ลิงก์ เบอร์โทร และเทียบกับกลโกงที่รู้จัก', 'bodyM', V.onV, 300); cap.textAlignHorizontal = 'CENTER'; ab.appendChild(cap);
  S.analyzing = an;

  // 05/06 Results
  async function infoRow(chars) { const r = al('HORIZONTAL', 'Info', 10); r.counterAxisAlignItems = 'CENTER'; pad(r, 12); r.cornerRadius = 16; fill(r, V.surfaceV); r.appendChild(icon('info', V.onV, 20)); const t = await text(chars, 'titleS', V.on); r.appendChild(t); t.layoutSizingHorizontal = 'FILL'; t.textAutoResize = 'HEIGHT'; return r; }
  async function result(name, x, level, summary) {
    const s = screen(name, x, ROW[0], { scroll: true }); add(s, appBar('ผลการตรวจข้อความ', true)); const b = body(s);
    const hero = card('Verdict', 10); hero.counterAxisAlignItems = 'CENTER';
    hero.appendChild(variant(C.gauge, 'Level=' + level).createInstance()); hero.appendChild(variant(C.badge, 'Level=' + level).createInstance());
    const sm = await text(summary, 'bodyM', V.onV, 320); sm.textAlignHorizontal = 'CENTER'; add(hero, sm); add(b, hero);
    return { s, b, hero };
  }
  const rd = await result('05 · Result – danger', col(4), 'Danger', 'หยุดก่อน! นี่คือรูปแบบของมิจฉาชีพ อย่าทำตาม อย่าโอนเงิน และอย่าให้ข้อมูลใด ๆ');
  add(rd.hero, await infoRow('ลักษณะ: แก๊งคอลเซ็นเตอร์อ้างเป็นตำรวจ'));
  add(rd.b, C.callout.createInstance()); add(rd.b, btn('Primary', 'แจ้งเตือน ลูกสาว สมใจ', 'chat'));
  const acts = al('VERTICAL', 'Actions', 8); add(acts, row('โทรสายด่วน 1441 (24 ชม.)', null, 'call')); HOT.resScammed = add(acts, row('โอนเงินไปแล้ว? ทำตามขั้นตอนนี้', null, 'healing')); add(acts, row('ส่งให้ลูกหลานดู', null, 'share')); add(rd.b, acts);
  add(rd.b, await text('ทำไมจึงได้ผลนี้', 'titleM', V.on));
  const why = al('VERTICAL', 'Signals', 8);
  for (const [t, dd] of [['อ้างเป็นเจ้าหน้าที่ / ตำรวจ', 'มิจฉาชีพมักอ้างเป็นหน่วยงานรัฐเพื่อให้กลัว'], ['ให้โอนเงินไป "บัญชีปลอดภัย"', 'ไม่มีหน่วยงานจริงขอให้โอนเงินเพื่อตรวจสอบ'], ['ห้ามวางสาย ห้ามบอกใคร', 'กดดันให้รีบและปิดบังคนรอบตัว']]) add(why, row(t, dd, 'error_outline', false));
  add(rd.b, why); add(rd.b, await text('ควรทำอย่างไรต่อ', 'titleM', V.on));
  const adv = card('Advice', 8); for (const t of ['1. อย่าโอนเงิน และอย่าบอกรหัส OTP', '2. วางสาย แล้วโทรถามหน่วยงานจากเบอร์ทางการเอง', '3. โทรสายด่วน 1441 หรือบอกลูกหลาน']) add(adv, await text(t, 'bodyM', V.on, 330)); add(rd.b, adv);
  HOT.againD = add(rd.b, btn('Outline', 'ตรวจรายการอื่น', 'search')); S.danger = rd.s;
  const rs = await result('06 · Result – safe', col(5), 'Safe', 'ยังไม่พบสัญญาณอันตราย แต่ถ้ามีคนขอเงินหรือรหัส ให้ระวังไว้เสมอ');
  add(rs.b, row('ส่งให้ลูกหลานดู', null, 'share')); add(rs.b, await text('ทำไมจึงได้ผลนี้', 'titleM', V.on));
  add(rs.b, row('ไม่พบคำหรือรูปแบบที่เป็นอันตราย', 'ตรวจคำ ลิงก์ เบอร์โทร และความคล้ายกลโกงที่รู้จักแล้ว', 'info', false));
  add(rs.b, await text('สิ่งที่ตรวจ', 'titleM', V.on)); const q = card('Input', 12, 16); add(q, await text('"พรุ่งนี้แม่จะไปหาที่บ้านนะ ทำกับข้าวไว้ด้วย คิดถึงหลาน"', 'bodyM', V.onV, 330)); add(rs.b, q);
  HOT.againS = add(rs.b, btn('Primary', 'ตรวจรายการอื่น', 'search')); S.safe = rs.s;

  // 07 History
  const hs = screen('07 · History', col(0), ROW[1], { scroll: true }); const hsb = body(hs, 14, 110);
  add(hsb, await text('ประวัติ', 'display', V.on));
  const sum = card('Summary', 10); add(sum, await text('ตรวจไปแล้ว', 'bodyM', V.onV));
  const big = al('HORIZONTAL', 'Count', 6); big.counterAxisAlignItems = 'BASELINE'; big.appendChild(await text('4', 'display', V.on)); big.appendChild(await text('ครั้ง', 'titleM', V.on)); add(sum, big, false);
  const stats = al('HORIZONTAL', 'Stats', 8);
  for (const [l, n, c] of [['อันตราย', '1', V.danger], ['น่าสงสัย', '2', V.warn], ['ปลอดภัย', '1', V.safe]]) {
    const t = al('VERTICAL', 'Stat', 2); pad(t, 12); t.cornerRadius = 16; fill(t, V.surfaceV); t.appendChild(await statusLine(true, l, c)); t.appendChild(await text(n, 'titleL', V.on)); add(stats, t, false); t.layoutGrow = 1;
  }
  add(sum, stats);
  const lock = al('HORIZONTAL', 'Privacy', 6); lock.counterAxisAlignItems = 'CENTER'; lock.appendChild(icon('lock', V.onV, 16)); lock.appendChild(await text('เข้ารหัส เก็บในเครื่องนี้เท่านั้น', 'labelS', V.onV)); add(sum, lock, false); add(hsb, sum);
  const wk = card('Last 7 days', 6); add(wk, await text('7 วันที่ผ่านมา OnTumMai ช่วยไว้ 6 ครั้ง', 'titleS', V.on));
  for (const [l, n] of [['สายที่เข้าข่ายมิจฉาชีพ', '2'], ['ข้อความอันตรายที่ตรวจพบเอง', '3'], ['เตือนก่อนเปิดแอปธนาคาร', '1']]) {
    const r = al('HORIZONTAL', 'Stat/' + l, 8); r.counterAxisAlignItems = 'CENTER'; const lt2 = await text(l, 'bodyM', V.onV); r.appendChild(lt2); lt2.layoutGrow = 1; r.appendChild(await text(n, 'titleS', V.primary)); add(wk, r);
  }
  add(hsb, wk);
  const filters = al('HORIZONTAL', 'Filters', 8); filters.layoutWrap = 'WRAP'; filters.counterAxisSpacing = 8;
  filters.appendChild(chip('ทั้งหมด 4', true)); filters.appendChild(chip('อันตราย 1', false, V.danger)); filters.appendChild(chip('น่าสงสัย 2', false, V.warn)); filters.appendChild(chip('ความเสี่ยงต่ำ 1', false, V.safe)); add(hsb, filters);
  add(hsb, await text('วันนี้', 'titleS', V.onV));
  HOT.histDanger = add(hsb, variant(C.history, 'Level=Danger').createInstance()); add(hsb, variant(C.history, 'Level=Warning').createInstance()); HOT.histSafe = add(hsb, variant(C.history, 'Level=Safe').createInstance());
  add(hsb, btn('Text', 'ลบประวัติทั้งหมด', null));
  HOT.historyTabs = tabBar(hs, 'History'); S.history = hs;

  // 08 Settings
  const st = screen('08 · Settings', col(1), ROW[1], { scroll: true }); const sb = body(st, 14, 110);
  add(sb, await text('ตั้งค่า', 'display', V.on)); add(sb, await statusLine(true, 'ผู้ดูแล: ลูกสาว สมใจ'), false); add(sb, await statusLine(false, 'ป้องกันสายโทร: ยังไม่เปิด'), false);
  add(sb, await text('ผู้ดูแล / ลูกหลาน', 'titleM', V.on));
  const cg = card('Caregiver', 12); const person = al('HORIZONTAL', 'Person', 14); person.counterAxisAlignItems = 'CENTER';
  person.appendChild(circle(52, V.primaryC, [await text('ล', 'titleL', V.onPrimaryC)]));
  const who = al('VERTICAL', 'Who'); who.appendChild(await text('ลูกสาว สมใจ', 'titleM', V.on)); who.appendChild(await text('0812345678', 'bodyL', V.onV)); who.appendChild(await text('somjai@gmail.com', 'bodyM', V.onV)); person.appendChild(who); who.layoutGrow = 1;
  const ed = btn('Text', 'แก้ไข', 'edit'); person.appendChild(ed); ed.layoutSizingHorizontal = 'HUG'; ed.paddingLeft = ed.paddingRight = 8; add(cg, person);
  add(cg, await toggleRow('ส่ง SMS แจ้งอัตโนมัติ', 'เมื่อเจอสายมิจฉาชีพ จะส่งข้อความหาคนนี้ทันที', true));
  add(cg, await toggleRow('ส่งสรุปรายสัปดาห์', 'ทุก 7 วัน บอกว่า OnTumMai ช่วยกันอะไรไว้บ้าง', true)); add(sb, cg);
  add(sb, await text('ป้องกันสายโทร', 'titleM', V.on)); HOT.setGuard = add(sb, row('ยังไม่เปิด', 'กรองสาย และฟังระหว่างคุย', 'shield'));
  add(sb, await text('ตรวจข้อความอัตโนมัติ', 'titleM', V.on));
  const mg = card('Message guard', 10); add(mg, await toggleRow('ตรวจ SMS และข้อความแชทให้อัตโนมัติ', 'SMS, LINE, Messenger, WhatsApp — ตรวจในเครื่อง ไม่ส่งข้อความออกไปไหน', true));
  add(mg, check(false, 'อ่านการแจ้งเตือนข้อความ', 'จำเป็น: เพื่อเห็นข้อความที่เข้ามา', 'mark_chat_read')); HOT.allowMsg = add(mg, btn('Outline', 'อนุญาต', 'mark_chat_read'));
  add(mg, await text('ถ้าขึ้นว่า "การตั้งค่าที่จำกัด" ให้เปิดข้อมูลแอป OnTumMai แตะ ⋮ มุมขวาบน แล้วเลือก "อนุญาตการตั้งค่าที่จำกัด" ก่อน', 'bodyS', V.onV, 335)); add(sb, mg);
  for (const [title, items] of [['ขนาดตัวอักษร', [['ปกติ', 'text_fields', false], ['ใหญ่', 'text_fields', true], ['ใหญ่มาก', 'text_fields', false]]], ['ธีม', [['ตามเครื่อง', 'brightness_auto', true], ['สว่าง', 'light_mode', false], ['มืด', 'dark_mode', false]]]]) {
    add(sb, await text(title, 'titleM', V.on)); const r = al('HORIZONTAL', title, 8);
    for (const [l, ic, sel] of items) { const c = variant(C.choice, 'Selected=' + sel).createInstance(); c.setProperties({ [P.ctLabel]: l, [P.ctIcon]: ICON[ic].id }); r.appendChild(c); c.layoutGrow = 1; }
    add(sb, r);
  }
  add(sb, await text('ความเป็นส่วนตัว', 'titleM', V.on)); const pv = card('Privacy'); add(pv, await toggleRow('บันทึกประวัติการตรวจ', 'เก็บแบบเข้ารหัสในเครื่องนี้เท่านั้น', true)); add(sb, pv);
  HOT.settingsTabs = tabBar(st, 'Settings'); S.settings = st;

  // 10 Call guard
  const g = screen('10 · Call guard', col(2), ROW[1], { scroll: true }); add(g, appBar('ป้องกันสายโทร', false)); const gb = body(g, 12);
  const lvl = card('Protection level', 10); const lh = al('HORIZONTAL', 'Header'); const lt = await text('ระดับการป้องกัน', 'titleS', V.on); lh.appendChild(lt); lt.layoutGrow = 1; lh.appendChild(await text('พร้อม 2/3', 'labelM', V.primary)); add(lvl, lh);
  const pb = figma.createFrame(); pb.name = 'Bar'; pb.resize(335, 8); pb.cornerRadius = 4; fill(pb, V.surfaceV); const pbi = figma.createRectangle(); pbi.resize(167, 8); pbi.cornerRadius = 4; fill(pbi, V.primary); pb.appendChild(pbi); add(lvl, pb); add(gb, lvl);
  add(gb, await stepHeader(1, 'เปิดการกรองสาย', false));
  const s1 = card('Screening', 10); add(s1, check(false, 'กรองสายก่อนเครื่องดัง', 'ยังไม่ได้เปิด', 'shield')); add(s1, btn('Primary', 'เปิดการกรองสาย', 'shield'));
  add(s1, check(false, 'การแจ้งเตือน', 'เปิดเพื่อให้รู้ว่าบล็อกสายใดไป', 'notifications')); add(s1, btn('Outline', 'อนุญาตการแจ้งเตือน', 'notifications')); add(gb, s1);
  add(gb, await text('เตือนก่อนโอนเงิน', 'titleS', V.onV));
  const tg = card('Transfer guard', 10); add(tg, await toggleRow('เตือนเมื่อเปิดแอปธนาคารหลังสายน่าสงสัย', 'ภายใน 30 นาที จะขึ้นเตือนเต็มจอและแจ้งผู้ดูแล', true));
  add(tg, check(true, 'รู้ว่าเปิดแอปใดอยู่', 'อนุญาตแล้ว', 'app_settings_alt')); add(tg, check(true, 'เตือนเต็มจอทับแอปธนาคาร', 'อนุญาตแล้ว', 'fullscreen'));
  add(tg, check(true, 'กำลังเฝ้าระวังอยู่', 'ถึง 14:35 น. หลังสายที่ OnTumMai ฟังแล้วเข้าข่ายมิจฉาชีพ', 'money_off')); add(gb, tg);
  add(gb, await stepHeader(2, 'ฟังระหว่างคุย', true));
  const s2 = card('Live listening', 6); add(s2, await text('ฟังเสียงปลายสายของเบอร์แปลก แล้วเตือนหรือวางสายให้ ไม่บันทึกเสียง', 'bodyM', V.onV, 335));
  for (const [t, dd, ic] of [['จับคู่ในแอปแล้ว', 'ทำครั้งเดียว ไม่ต้องจับคู่ใหม่', 'link'], ['ตัวช่วยฟังสาย', 'ทำงานอยู่ ไม่ต้องเชื่อมใหม่จนกว่าจะปิดเปิดเครื่อง', 'hearing'], ['รู้ว่ารับสายหรือวางสายแล้ว', 'อนุญาตแล้ว', 'call'], ['เริ่มฟังเองได้ทันทีที่มีสาย', 'อนุญาตแล้ว', 'battery_charging_full'], ['เตือนเต็มจอทับหน้าโทร', 'อนุญาตแล้ว', 'fullscreen'], ['โมเดลแปลงเสียงภาษาไทย', 'ติดตั้งแล้ว (133 MB)', 'hearing']]) add(s2, check(true, t, dd, ic));
  const models = al('HORIZONTAL', 'Model', 8); for (const [l, sel] of [['แม่นยำ', false], ['เร็ว', false], ['ภาษาไทย', true]]) { const c = chip(l, sel); models.appendChild(c); c.layoutGrow = 1; c.primaryAxisAlignItems = 'CENTER'; } add(s2, models);
  add(s2, btn('Outline', 'ทดสอบการฟัง: กดแล้วพูด 6 วินาที', 'hearing'));
  add(s2, await toggleRow('เปิดฟังระหว่างคุย', 'พร้อมใช้กับสายถัดไป', true)); add(s2, await toggleRow('วางสายอัตโนมัติ', 'เมื่อแน่ใจว่าเป็นมิจฉาชีพ (แตะยกเลิกได้)', true)); add(gb, s2);
  HOT.pair = add(gb, btn('Tonal', 'ตั้งค่าทีละขั้น (5 ขั้น)', 'link')); S.guard = g;

  // 11 Pairing wizard
  async function wizard(n, x, ic, title, text1, action, status) {
    const w = screen('11 · Pairing wizard ' + n + '/5', x, ROW[1]); w.paddingTop = 36; w.paddingLeft = w.paddingRight = 20; w.paddingBottom = 24; w.itemSpacing = 14;
    const top = al('HORIZONTAL', 'Top', 12); top.counterAxisAlignItems = 'CENTER';
    const close = C.iconBtn.createInstance(); close.setProperties({ [P.ibIcon]: ICON.close.id }); close.name = 'Close'; top.appendChild(close);
    const tc = al('VERTICAL', 'Title'); tc.appendChild(await text('ตั้งค่าการฟังสาย', 'titleM', V.on)); tc.appendChild(await text('ขั้นที่ ' + n + ' จาก 5', 'bodyS', V.onV)); top.appendChild(tc); add(w, top);
    const seg = al('HORIZONTAL', 'Progress', 6); for (let i = 1; i <= 5; i++) { const s = figma.createFrame(); s.resize(60, 6); s.cornerRadius = 3; fill(s, i <= n ? V.primary : V.surfaceV); seg.appendChild(s); s.layoutGrow = 1; } add(w, seg);
    const mid = al('VERTICAL', 'Step', 12); mid.counterAxisAlignItems = 'CENTER'; mid.paddingTop = 40;
    mid.appendChild(circle(104, V.primaryC, [icon(ic, V.primary, 48)]));
    const tt = await text(title, 'headS', V.on, 371); tt.textAlignHorizontal = 'CENTER'; add(mid, tt);
    const bd = await text(text1, 'bodyL', V.onV, 371); bd.textAlignHorizontal = 'CENTER'; add(mid, bd);
    add(mid, btn('Outline', action, null));
    if (status) { const s = al('HORIZONTAL', 'Status', 8); s.counterAxisAlignItems = 'CENTER'; pad(s, 10, 16); s.cornerRadius = 20; fill(s, V.safeC); s.appendChild(icon('check_circle', V.safe, 20)); s.appendChild(await text(status, 'labelM', V.onSafeC)); mid.appendChild(s); }
    add(w, mid); mid.layoutGrow = 1;
    const nav = al('HORIZONTAL', 'Nav', 12); nav.counterAxisAlignItems = 'CENTER'; let back = null;
    if (n > 1) { back = btn('Text', 'ย้อนกลับ', null); nav.appendChild(back); back.layoutSizingHorizontal = 'HUG'; }
    const sp2 = al('HORIZONTAL', 'Spacer'); nav.appendChild(sp2); sp2.layoutGrow = 1;
    const next = btn('Primary', 'ถัดไป', null); nav.appendChild(next); next.resize(200, 56); add(w, nav);
    return { w, close, back, next };
  }
  const w1 = await wizard(1, col(3), 'info', 'เปิดโหมดนักพัฒนา', 'ในหน้าเกี่ยวกับโทรศัพท์ แตะ "หมายเลขบิลด์" ติดกัน 7 ครั้ง จนขึ้นว่าเป็นนักพัฒนาแล้ว (บางรุ่นอยู่ใน "เวอร์ชัน")', 'เปิดหน้าเกี่ยวกับโทรศัพท์', null);
  const w2 = await wizard(2, col(4), 'wifi', 'ต่อ Wi‑Fi', 'ต่อ Wi‑Fi ที่บ้าน หรือฮอตสปอตก็ได้ ไม่ต้องมีอินเทอร์เน็ต', 'เปิดการตั้งค่า Wi‑Fi', 'ต่อ Wi‑Fi แล้ว');
  S.w1 = w1.w; S.w2 = w2.w; HOT.w1 = w1; HOT.w2 = w2;

  // 09 Transfer check
  async function txStep(n, title, sub, build, nextLabel) {
    const s = screen('09 · Transfer check ' + n + '/4', col(n - 1), ROW[2]); add(s, appBar('ตรวจก่อนโอนเงิน', false));
    const b = body(s, 14); b.paddingTop = 4;
    add(b, variant(C.steps, 'Step=' + n).createInstance()); b.appendChild(await text('ขั้นที่ ' + n + ' จาก 4', 'bodyS', V.onV));
    const head2 = al('VERTICAL', 'Title', 2); head2.paddingTop = 10; head2.appendChild(await text(title, 'headS', V.on)); head2.appendChild(await text(sub, 'bodyM', V.onV, 371)); add(b, head2);
    await build(b);
    const nav = al('HORIZONTAL', 'Nav bar', 12); nav.counterAxisAlignItems = 'CENTER'; pad(nav, 16, 20); fill(nav, V.bg); let back = null;
    if (n > 1) { back = btn('Text', 'ย้อนกลับ', null); nav.appendChild(back); back.layoutSizingHorizontal = 'HUG'; }
    const sp2 = al('HORIZONTAL', 'Spacer'); nav.appendChild(sp2); sp2.layoutGrow = 1;
    const next = btn('Primary', nextLabel || 'ถัดไป', null); nav.appendChild(next); next.resize(180, 56);
    s.appendChild(nav); nav.layoutPositioning = 'ABSOLUTE'; nav.primaryAxisSizingMode = 'FIXED'; nav.resize(W, nav.height); nav.x = 0; nav.y = H - nav.height - 8; nav.constraints = { horizontal: 'STRETCH', vertical: 'MAX' }; s.numberOfFixedChildren = 1;
    return { s, back, next };
  }
  const field2 = (label, value) => { const f = C.field.createInstance(); f.setProperties({ [P.tfLabel]: label, [P.tfValue]: value }); return f; };
  const tx1 = await txStep(1, 'จะโอนเงินเท่าไร', 'ไม่ใส่ก็ได้', async b => add(b, field2('จำนวนเงิน (บาท)', '฿ 50,000')));
  const tx2 = await txStep(2, 'รู้จักผู้รับเงินไหม', 'เคยเจอตัวจริง หรือเป็นญาติ/เพื่อนที่ติดต่อได้', async b => {
    for (const [ic, t, dd, sel] of [['person', 'รู้จัก', 'เคยเจอตัว หรือเป็นญาติ/เพื่อน', false], ['person_search', 'ไม่รู้จัก', 'รู้จักแค่ทางโทรศัพท์หรือออนไลน์', true]]) {
      const c = al('HORIZONTAL', 'Choice/' + t, 14); c.counterAxisAlignItems = 'CENTER'; pad(c, 18); radius(c, R.row); fill(c, sel ? V.primaryC : V.surface); c.strokes = [paint(sel ? V.primary : V.outlineV)]; c.strokeWeight = sel ? 2 : 1;
      c.appendChild(icon(ic, sel ? V.primary : V.onV, 28)); const cl = al('VERTICAL', 'Text'); cl.appendChild(await text(t, 'titleM', V.on)); cl.appendChild(await text(dd, 'bodyS', V.onV)); c.appendChild(cl); cl.layoutGrow = 1; add(b, c);
    }
  });
  const tx3 = await txStep(3, 'มีเหตุการณ์เหล่านี้ไหม', 'เลือกแล้ว 2 ข้อ', async b => {
    const list = al('VERTICAL', 'Situations', 8);
    for (const [l, on] of [['ถูกบอกให้โอนเงินไป "บัญชีปลอดภัย" หรือเพื่อ "ตรวจสอบเงิน"', true], ['ผู้ติดต่ออ้างเป็นตำรวจ เจ้าหน้าที่รัฐ หรือธนาคาร', true], ['มีคนโทรหรือแชทมาบอกให้โอน', false], ['ถูกบอกว่าห้ามบอกใคร หรือห้ามวางสาย', false], ['ถูกเร่งให้โอนด่วน ไม่มีเวลาคิด', false], ['ถูกขอให้ติดตั้งแอปหรือแชร์หน้าจอ', false]]) {
      const r = al('HORIZONTAL', 'Situation', 12); r.counterAxisAlignItems = 'CENTER'; pad(r, 12, 16); radius(r, R.row); fill(r, on ? V.primaryC : V.surface);
      r.appendChild(icon(on ? 'check_box' : 'check_box_outline_blank', on ? V.primary : V.outline, 24)); const t = await text(l, 'bodyM', V.on); r.appendChild(t); t.layoutGrow = 1; t.textAutoResize = 'HEIGHT'; add(list, r);
    }
    add(b, list);
  });
  const tx4 = await txStep(4, 'เขาบอกว่าอะไร', 'ไม่บังคับ ใส่แล้วช่วยให้ตรวจแม่นขึ้น', async b => add(b, field2('เขาบอกว่าอะไร (ไม่บังคับ)', 'โทรมาบอกว่าเป็นตำรวจ บัญชีพัวพันคดี ให้โอนไปตรวจสอบ')), 'ประเมินความเสี่ยง');
  S.tx = [tx1, tx2, tx3, tx4];

  // 13/14 Scam alert
  async function alertScreen(name, x, safe) {
    const a = screen(name, x, ROW[2]);
    a.fills = [{ type: 'GRADIENT_LINEAR', gradientTransform: [[0, 1, 0], [-1, 0, 1]], gradientStops: [{ position: 0, color: Object.assign(hex(safe ? '#0F7A4A' : '#C81E1E'), { a: 1 }) }, { position: 1, color: Object.assign(hex(safe ? '#0A4A30' : '#7F1212'), { a: 1 }) }] }];
    a.paddingTop = 36; a.paddingLeft = a.paddingRight = 24; a.paddingBottom = 24; a.itemSpacing = 14;
    const top = al('HORIZONTAL', 'Top'); top.counterAxisAlignItems = 'CENTER'; const brand2 = await text('OnTumMai', 'titleS', 'white'); brand2.opacity = 0.85; top.appendChild(brand2); brand2.layoutGrow = 1; const x2 = icon('close', 'white', 24); x2.name = 'Close'; top.appendChild(x2); add(a, top);
    const mid = al('VERTICAL', 'Message', 12); mid.counterAxisAlignItems = 'CENTER'; mid.primaryAxisAlignItems = 'CENTER';
    const o2 = circle(104, null, [icon(safe ? 'verified_user' : 'gpp_maybe', 'white', 60)]); o2.fills = [{ type: 'SOLID', color: { r: 1, g: 1, b: 1 }, opacity: 0.22 }];
    const o1 = circle(140, null, [o2]); o1.fills = [{ type: 'SOLID', color: { r: 1, g: 1, b: 1 }, opacity: 0.16 }]; o1.name = 'Pulse'; mid.appendChild(o1);
    const h = await text(safe ? 'วางสายให้แล้ว' : 'หยุด! สายนี้คือมิจฉาชีพ', 'headM', 'white', 363); h.textAlignHorizontal = 'CENTER'; add(mid, h);
    const sub = await text(safe ? 'คุณปลอดภัยแล้ว อย่าโทรกลับเบอร์นี้ และอย่าทำตามที่เขาบอก' : 'อย่าโอนเงิน อย่าบอกรหัส OTP เลขบัญชี หรือเลขบัตรประชาชน', 'titleM', 'white', 363); sub.textAlignHorizontal = 'CENTER'; add(mid, sub);
    const glass = n2 => { const f = al('VERTICAL', n2, 2); pad(f, 16); f.cornerRadius = 22; f.fills = [{ type: 'SOLID', color: { r: 1, g: 1, b: 1 }, opacity: 0.14 }]; return f; };
    const info = glass('Caught'); info.appendChild(await text('เบอร์ 02-123-4567', 'titleM', 'white')); info.appendChild(await text('แก๊งคอลเซ็นเตอร์อ้างเป็นตำรวจ', 'bodyL', 'white')); const heard = await text('ได้ยินว่า: ให้โอนเงินไป "บัญชีปลอดภัย"', 'bodyM', 'white'); heard.opacity = 0.8; info.appendChild(heard); add(mid, info);
    const sms = glass('Caregiver told'); sms.layoutMode = 'HORIZONTAL'; sms.itemSpacing = 12; sms.counterAxisAlignItems = 'CENTER'; sms.appendChild(icon('check_circle', 'white', 24)); sms.appendChild(await text('ส่งข้อความแจ้ง ลูกสาว สมใจ แล้ว', 'bodyL', 'white')); add(mid, sms);
    add(a, mid); mid.layoutGrow = 1;
    const acc = safe ? hex('#0F7A4A') : hex('#C81E1E');
    async function whiteBtn(label, ic) { const b = al('HORIZONTAL', 'Button/' + label, 10); b.primaryAxisAlignItems = 'CENTER'; b.counterAxisAlignItems = 'CENTER'; b.paddingTop = b.paddingBottom = 18; b.cornerRadius = 32; b.fills = [WHITE]; const i2 = icon(ic, V.on, 26); for (const g2 of i2.findAll(n2 => n2.name === 'glyph')) g2.fills = [{ type: 'SOLID', color: acc }]; b.appendChild(i2); const t = await text(label, 'titleL', null); t.fills = [{ type: 'SOLID', color: acc }]; b.appendChild(t); return b; }
    async function ghost(label, ic) { const b = al('HORIZONTAL', 'Button/' + label, 10); b.primaryAxisAlignItems = 'CENTER'; b.counterAxisAlignItems = 'CENTER'; b.paddingTop = b.paddingBottom = 14; b.cornerRadius = 28; b.strokes = [{ type: 'SOLID', color: { r: 1, g: 1, b: 1 }, opacity: 0.7 }]; b.strokeWeight = 1.5; b.appendChild(icon(ic, 'white', 22)); b.appendChild(await text(label, 'titleS', 'white')); return b; }
    const res = { a, close: x2 };
    if (!safe) {
      res.hang = add(a, await whiteBtn('วางสายเลย (4)', 'call_end'));
      res.keep = await text('ยกเลิก ฉันรู้จักคนนี้', 'titleS', 'white'); res.keep.textAlignHorizontal = 'CENTER'; add(a, res.keep);
    } else {
      add(a, await whiteBtn('โทรหา ลูกสาว สมใจ', 'call')); add(a, await ghost('ส่งอีเมลแจ้ง ลูกสาว สมใจ', 'mail')); add(a, await ghost('โทรสายด่วน 1441', 'support_agent'));
      res.done = await text('ปิด', 'titleS', 'white'); res.done.textAlignHorizontal = 'CENTER'; add(a, res.done);
    }
    return res;
  }
  S.alert = await alertScreen('13 · Scam alert – countdown', col(4), false);
  S.hung = await alertScreen('14 · Scam alert – hung up', col(5), true);


  // ================================================================ new protection features
  const gradient = (a, b) => [{ type: 'GRADIENT_LINEAR', gradientTransform: [[0, 1, 0], [-1, 0, 1]], gradientStops: [{ position: 0, color: Object.assign(hex(a), { a: 1 }) }, { position: 1, color: Object.assign(hex(b), { a: 1 }) }] }];
  const glassBox = (n2, gap) => { const f = al('VERTICAL', n2, gap || 2); pad(f, 16); f.cornerRadius = 22; f.fills = [{ type: 'SOLID', color: { r: 1, g: 1, b: 1 }, opacity: 0.14 }]; return f; };
  async function solidBtn(label, accent, ic) { const b = al('HORIZONTAL', 'Button/' + label, 10); b.primaryAxisAlignItems = 'CENTER'; b.counterAxisAlignItems = 'CENTER'; b.paddingTop = b.paddingBottom = 18; b.cornerRadius = 32; b.fills = [WHITE]; if (ic) { const i2 = icon(ic, V.on, 24); for (const g2 of i2.findAll(n2 => n2.name === 'glyph')) g2.fills = [{ type: 'SOLID', color: hex(accent) }]; b.appendChild(i2); } const t = await text(label, 'titleM', null); t.fills = [{ type: 'SOLID', color: hex(accent) }]; b.appendChild(t); return b; }
  async function ghostBtn(label, ic) { const b = al('HORIZONTAL', 'Button/' + label, 10); b.primaryAxisAlignItems = 'CENTER'; b.counterAxisAlignItems = 'CENTER'; b.paddingTop = b.paddingBottom = 14; b.cornerRadius = 28; b.strokes = [{ type: 'SOLID', color: { r: 1, g: 1, b: 1 }, opacity: 0.7 }]; b.strokeWeight = 1.5; b.appendChild(icon(ic, 'white', 22)); b.appendChild(await text(label, 'titleS', 'white')); return b; }
  async function bullet(parent, chars, color) { const r = al('HORIZONTAL', 'Bullet', 8); r.appendChild(await text('•', 'bodyL', color)); const t = await text(chars, 'bodyL', color); r.appendChild(t); t.layoutGrow = 1; t.textAutoResize = 'HEIGHT'; add(parent, r); return r; }

  // 15/16 Stop before you transfer (over the bank app)
  async function transferScreen(name, x, dangerous) {
    const a = screen(name, x, ROW[3]); a.fills = gradient(dangerous ? '#C81E1E' : '#B45309', dangerous ? '#7F1212' : '#6B3006');
    a.paddingTop = 36; a.paddingLeft = a.paddingRight = 24; a.paddingBottom = 24; a.itemSpacing = 12;
    const brand2 = await text('OnTumMai', 'titleS', 'white'); brand2.opacity = 0.85; add(a, brand2);
    const mid = al('VERTICAL', 'Message', 10); mid.counterAxisAlignItems = 'CENTER'; mid.primaryAxisAlignItems = 'CENTER';
    const o2 = circle(96, null, [icon('money_off', 'white', 54)]); o2.fills = [{ type: 'SOLID', color: { r: 1, g: 1, b: 1 }, opacity: 0.22 }];
    const o1 = circle(128, null, [o2]); o1.fills = [{ type: 'SOLID', color: { r: 1, g: 1, b: 1 }, opacity: 0.16 }]; o1.name = 'Pulse'; mid.appendChild(o1);
    const h = await text(dangerous ? 'หยุดก่อนโอนเงิน!' : 'ก่อนโอนเงิน ตรวจให้แน่ใจ', 'headM', 'white', 363); h.textAlignHorizontal = 'CENTER'; add(mid, h);
    const sub = await text(dangerous ? 'คุณเพิ่งคุยกับเบอร์ 02-123-4567 เมื่อ 4 นาทีที่แล้ว ซึ่ง OnTumMai ฟังแล้วเข้าข่ายมิจฉาชีพ แล้วกำลังเปิดแอป K PLUS'
      : 'คุณเพิ่งรับสายจากเบอร์ที่ซ่อนไว้ เมื่อสักครู่ แล้วกำลังเปิดแอป SCB EASY', 'titleS', 'white', 363); sub.textAlignHorizontal = 'CENTER'; sub.opacity = 0.92; add(mid, sub);
    const tips = glassBox('If someone asks you to transfer', 6); add(tips, await text('ถ้ามีคนบอกให้โอนเงิน', 'titleS', 'white'));
    await bullet(tips, 'ตำรวจ ศาล ธนาคาร หรือหน่วยงานรัฐ ไม่เคยให้โอนเงินเพื่อ "ตรวจสอบบัญชี"', 'white');
    await bullet(tips, 'อย่าโอนไปบัญชีที่คนในสายบอก แม้จะอ้างว่าปลอดภัย', 'white');
    await bullet(tips, 'วางสายก่อน แล้วโทรถามลูกหลาน', 'white'); add(mid, tips);
    add(a, mid); mid.layoutGrow = 1;
    const res = { a };
    res.leave = add(a, await solidBtn('ไม่โอนแล้ว ออกจากแอปธนาคาร', dangerous ? '#C81E1E' : '#B45309', null));
    if (dangerous) res.call = add(a, await ghostBtn('โทรถาม ลูกสาว สมใจ ก่อน', 'call'));
    res.hotline = add(a, await ghostBtn('โทรสายด่วน 1441', 'support_agent'));
    res.go = await text(dangerous ? 'ฉันตรวจแล้ว จะโอนต่อ (10)' : 'ฉันตรวจแล้ว จะโอนต่อ (5)', 'titleS', 'white'); res.go.opacity = 0.5; res.go.textAlignHorizontal = 'CENTER'; add(a, res.go);
    return res;
  }
  S.transfer = await transferScreen('15 · Stop before transfer – scam call', col(0), true);
  S.transferSoft = await transferScreen('16 · Stop before transfer – unknown call', col(1), false);

  // 17/18 App check
  async function appScan(name, x, found) {
    const s = screen(name, x, ROW[3], { scroll: true }); add(s, appBar('ตรวจแอปในเครื่อง', false)); const b = body(s, 12);
    const sum2 = al('HORIZONTAL', 'Summary', 14); sum2.counterAxisAlignItems = 'CENTER'; pad(sum2, 18); radius(sum2, R.card); fill(sum2, found ? V.dangerC : V.safeC);
    sum2.appendChild(circle(52, found ? V.danger : V.safe, [icon(found ? 'gpp_maybe' : 'gpp_good', 'white', 30)]));
    const st2 = al('VERTICAL', 'Text', 2); st2.appendChild(await text(found ? 'พบแอปอันตราย 2 แอป' : 'ไม่พบแอปเสี่ยง', 'titleL', found ? V.onDangerC : V.onSafeC));
    st2.appendChild(await text('ตรวจแล้ว 187 แอป เวลา 10:47 น.', 'bodyS', found ? V.onDangerC : V.onSafeC)); sum2.appendChild(st2); st2.layoutGrow = 1; add(b, sum2);
    if (found) {
      for (const [label, pkg, reasons, admin, acc] of [
        ['AnyDesk', 'com.anydesk.anydeskandroid', ['แอปควบคุมเครื่องจากระยะไกล มิจฉาชีพใช้ดูหน้าจอและกดโอนเงินแทนคุณ', 'เปิดสิทธิ์ "การช่วยเหลือพิเศษ" ไว้ อ่านหน้าจอและกดแทนคุณได้'], false, true],
        ['กรมที่ดิน', 'com.land.dept.th', ['ชื่อเหมือนหน่วยงานรัฐหรือธนาคาร แต่ไม่ได้มาจาก Play Store', 'ตั้งตัวเองเป็น "ผู้ดูแลอุปกรณ์" ทำให้ลบยาก', 'อ่าน SMS ได้ อาจขโมยรหัส OTP'], true, false]]) {
        const c = card('App/' + label, 8); c.strokes = [paint(V.danger)]; c.strokeWeight = 1.5;
        const top = al('HORIZONTAL', 'Header', 12); top.counterAxisAlignItems = 'CENTER'; const ch = chipFrame(48); ch.appendChild(icon('android', V.onV, 26)); top.appendChild(ch);
        const nm = al('VERTICAL', 'Name'); nm.appendChild(await text(label, 'titleM', V.on)); nm.appendChild(await text(pkg, 'bodyS', V.onV)); top.appendChild(nm); nm.layoutGrow = 1;
        top.appendChild(variant(C.badge, 'Level=Danger').createInstance()); add(c, top);
        for (const r of reasons) await bullet(c, r, V.on);
        if (admin) add(c, btn('Outline', '1. ปิดสิทธิ์ผู้ดูแลอุปกรณ์ก่อน', 'admin_panel_settings'));
        const del = add(c, btn('Primary', admin ? '2. ลบแอปนี้' : 'ลบแอปนี้', 'delete')); fill(del, V.danger);
        if (acc) add(c, btn('Outline', 'ปิดการช่วยเหลือพิเศษของแอปนี้', 'touch_app'));
        add(c, btn('Text', 'ดูข้อมูลแอป', null)); add(b, c);
      }
    }
    const tip = card('Tips', 6); add(tip, await text('รู้ไว้', 'titleS', V.on));
    for (const t of ['ธนาคารและหน่วยงานรัฐไม่ส่งลิงก์ให้โหลดแอปทาง SMS หรือ LINE', 'ถ้ามีคนโทรมาให้ติดตั้งแอป (เช่น AnyDesk) ให้วางสายทันที', 'ถ้าเคยกรอกรหัสในแอปที่ลบไป ให้โทรหาธนาคารและเปลี่ยนรหัส']) await bullet(tip, t, V.onV);
    add(b, tip);
    const again = add(b, btn('Outline', 'ตรวจอีกครั้ง', 'refresh'));
    return { s, again };
  }
  S.appsFound = await appScan('17 · App check – found', col(2), true);
  S.appsClean = await appScan('18 · App check – clean', col(3), false);

  // 19 Message warning on the lock screen
  const ls = screen('19 · Scam message notification', col(4), ROW[3]); ls.fills = gradient('#1B2A4A', '#0A1228'); ls.paddingTop = 70; ls.paddingLeft = ls.paddingRight = 16; ls.itemSpacing = 14; ls.counterAxisAlignItems = 'CENTER';
  const clock = await text('10:47', 'display', 'white'); clock.fontSize = 72; clock.lineHeight = { unit: 'PIXELS', value: 86 }; add(ls, clock, false);
  add(ls, await text('วันเสาร์ 29 พฤศจิกายน', 'titleS', 'white'), false);
  const gapL = figma.createFrame(); gapL.resize(10, 60); gapL.fills = []; ls.appendChild(gapL);
  async function notif(name, appLabel, title, body2, color) {
    const n2 = al('VERTICAL', name, 4); pad(n2, 14, 16); n2.cornerRadius = 22; n2.fills = [{ type: 'SOLID', color: { r: 1, g: 1, b: 1 }, opacity: 0.94 }];
    const h2 = al('HORIZONTAL', 'App', 6); h2.counterAxisAlignItems = 'CENTER'; const ai3 = APP_ICON.createInstance(); ai3.resize(18, 18); h2.appendChild(ai3); h2.appendChild(await text(appLabel, 'labelS', color || V.onV)); add(n2, h2);
    add(n2, await text(title, 'titleS', V.on, 340)); add(n2, await text(body2, 'bodyS', V.onV, 340)); return add(ls, n2);
  }
  await notif('SMS', 'ข้อความ · เมื่อสักครู่', 'KBank', 'แจ้งเตือน! บัญชีของท่านถูกระงับ กรุณายืนยันตัวตนที่ kbank-verify.xyz');
  HOT.msgNotif = await notif('OnTumMai warning', 'OnTumMai · เมื่อสักครู่', 'อันตราย! ข้อความจาก ข้อความ · KBank', 'ลิงก์ปลอมแอบอ้างธนาคาร\nอย่ากดลิงก์ อย่าโทรกลับ และอย่าโอนเงิน\nแตะเพื่อดูเหตุผล', V.danger);
  const lsHint = await text('OnTumMai ตรวจ SMS, LINE, Messenger, WhatsApp ให้เองในเครื่อง', 'bodyS', 'white', 340); lsHint.opacity = 0.75; lsHint.textAlignHorizontal = 'CENTER'; add(ls, lsHint);
  S.msgLock = ls;

  // 20 What the caregiver receives every week
  const cs = screen('20 · Weekly summary (caregiver phone)', col(5), ROW[3]); add(cs, appBar('OnTumMai (แม่)', false)); const csb = body(cs, 12);
  async function bubble(chars, time) { const bb = al('VERTICAL', 'SMS', 4); pad(bb, 14, 16); bb.cornerRadius = 20; fill(bb, V.surface); add(bb, await text(chars, 'bodyM', V.on, 300)); const tm = await text(time, 'labelS', V.onV); add(bb, tm, false); csb.appendChild(bb); bb.layoutSizingHorizontal = 'HUG'; return bb; }
  await bubble('OnTumMai แจ้งเตือน: เครื่องนี้เพิ่งได้รับสายที่เข้าข่ายมิจฉาชีพ (แก๊งคอลเซ็นเตอร์อ้างเป็นตำรวจ) จากเบอร์ 02-123-4567 เวลา 14:05 น. ระบบเตือนและวางสายให้แล้ว กรุณาโทรหาเจ้าของเครื่องโดยเร็ว', 'พฤ. 14:05');
  await bubble('OnTumMai สรุปสัปดาห์ (22 พ.ย.-29 พ.ย.): สายมิจฉาชีพ 2, วางสายให้ 1, ข้อความอันตราย 3, เตือนก่อนโอนเงิน 1 มีการเปิดแอปธนาคารหลังสายน่าสงสัย ควรโทรถามว่าไม่ได้โอนเงิน', 'ส. 09:12');
  const csHint = await text('ส่งอัตโนมัติทุก 7 วัน เก็บแค่จำนวนครั้ง ไม่เก็บเบอร์หรือข้อความ', 'bodyS', V.onV, 371); add(csb, csHint);
  S.weekly = cs;

  // 21–27 "I was scammed" guide
  async function guide(n, ic, title, text1, action, extra) {
    const w = screen('2' + n + ' · Scammed guide ' + n + '/7', col(n - 1), ROW[4]); w.paddingTop = 36; w.paddingLeft = w.paddingRight = 20; w.paddingBottom = 24; w.itemSpacing = 14;
    const top = al('HORIZONTAL', 'Top', 12); top.counterAxisAlignItems = 'CENTER';
    const close = C.iconBtn.createInstance(); close.setProperties({ [P.ibIcon]: ICON.close.id }); close.name = 'Close'; top.appendChild(close);
    const tc = al('VERTICAL', 'Title'); tc.appendChild(await text('โดนหลอกแล้ว ทำอย่างไร', 'titleM', V.on)); tc.appendChild(await text('ขั้นที่ ' + n + ' จาก 7', 'bodyS', V.onV)); top.appendChild(tc); add(w, top);
    const seg = al('HORIZONTAL', 'Progress', 6); for (let i = 1; i <= 7; i++) { const sg = figma.createFrame(); sg.resize(40, 6); sg.cornerRadius = 3; fill(sg, i <= n ? V.primary : V.surfaceV); seg.appendChild(sg); sg.layoutGrow = 1; } add(w, seg);
    const mid = al('VERTICAL', 'Step', 12); mid.counterAxisAlignItems = 'CENTER'; mid.paddingTop = extra ? 8 : 32;
    mid.appendChild(circle(extra ? 80 : 104, V.primaryC, [icon(ic, V.primary, extra ? 38 : 48)]));
    const tt = await text(title, 'headS', V.on, 371); tt.textAlignHorizontal = 'CENTER'; add(mid, tt);
    const bd = await text(text1, 'bodyL', V.onV, 371); bd.textAlignHorizontal = 'CENTER'; add(mid, bd);
    let act = null; if (action) act = add(mid, btn('Outline', action, null));
    if (extra) await extra(mid);
    add(w, mid); mid.layoutGrow = 1;
    const nav = al('HORIZONTAL', 'Nav', 12); nav.counterAxisAlignItems = 'CENTER'; let back = null;
    if (n > 1) { back = btn('Text', 'ย้อนกลับ', null); nav.appendChild(back); back.layoutSizingHorizontal = 'HUG'; }
    const sp3 = al('HORIZONTAL', 'Spacer'); nav.appendChild(sp3); sp3.layoutGrow = 1;
    const next = btn('Primary', n === 7 ? 'เสร็จแล้ว' : 'ถัดไป', null); nav.appendChild(next); next.resize(200, 56); add(w, nav);
    return { w, close, back, next, act };
  }
  const banks = async mid => {
    const list = card('Bank hotlines', 0, 4); list.paddingLeft = list.paddingRight = 14;
    for (const [bk, num] of [['กสิกรไทย (K PLUS)', '02-888-8888'], ['ไทยพาณิชย์ (SCB)', '02-777-7777'], ['กรุงไทย', '02-111-1111'], ['กรุงเทพ (บัวหลวง)', '1333'], ['กรุงศรี', '1572'], ['ทีทีบี (ttb)', '1428'], ['ออมสิน', '1115'], ['ธ.ก.ส.', '02-555-0555']]) {
      const r = al('HORIZONTAL', 'Bank/' + bk, 8); r.counterAxisAlignItems = 'CENTER'; r.paddingTop = r.paddingBottom = 9; const bt = await text(bk, 'bodyM', V.on); r.appendChild(bt); bt.layoutGrow = 1;
      r.appendChild(await text(num, 'titleS', V.primary)); r.appendChild(icon('call', V.primary, 18)); add(list, r);
    }
    add(list, await text('… และอีก 6 ธนาคาร', 'bodyS', V.onV)); add(mid, list);
  };
  S.guide = [
    await guide(1, 'pan_tool', 'หยุดคุยกับคนร้ายก่อน', 'วางสาย เลิกตอบแชท และไม่โอนเพิ่ม แม้เขาจะขู่ หรือบอกว่าโอนอีกนิดจะได้เงินคืน\n\nระวังคนที่อ้างว่า "ช่วยตามเงินคืนได้" แต่ขอค่าธรรมเนียม นั่นคือการหลอกซ้ำ'),
    await guide(2, 'support_agent', 'โทร 1441 ให้ระงับบัญชีคนร้าย', 'ศูนย์ AOC 1441 รับเรื่องตลอด 24 ชั่วโมง และสั่งระงับบัญชีที่รับเงินได้ทันที\n\nยิ่งโทรเร็ว ยิ่งมีโอกาสได้เงินคืน', 'โทร 1441 เดี๋ยวนี้'),
    await guide(3, 'account_balance', 'โทรหาธนาคารของคุณ', 'แจ้งว่าโดนหลอกโอนเงิน ขอระงับบัญชีหรือบัตร และเปลี่ยนรหัสแอปธนาคาร (เบอร์ที่ถูกต้องดูได้ที่หลังบัตร ATM)', null, banks),
    await guide(4, 'local_police', 'แจ้งความออนไลน์', 'แจ้งความได้ที่เว็บ thaipoliceonline.go.th ตลอด 24 ชั่วโมง ไม่ต้องไปโรงพัก\n\nใบแจ้งความใช้ประกอบการขอเงินคืนจากธนาคาร', 'เปิดเว็บแจ้งความออนไลน์'),
    await guide(5, 'photo_camera', 'เก็บหลักฐานไว้', 'อย่าลบแชทหรือ SMS ให้แคปหน้าจอเก็บไว้:\n• เบอร์โทรหรือ LINE ของคนร้าย\n• เลขบัญชีและชื่อบัญชีที่โอนไป\n• สลิปการโอน วันที่ และเวลา\n• ลิงก์หรือแอปที่ถูกให้กด/ติดตั้ง'),
    await guide(6, 'family_restroom', 'บอกลูกสาว สมใจ', 'ไม่ต้องอาย ใคร ๆ ก็โดนหลอกได้ ให้ลูกสาว สมใจ ช่วยโทรหาธนาคารและติดตามเรื่อง', 'ส่งข้อความหาลูกสาว สมใจ'),
    await guide(7, 'app_shortcut', 'ตรวจเครื่องและเปลี่ยนรหัส', 'ถ้าเคยติดตั้งแอปตามที่คนร้ายบอก ให้ลบทิ้ง แล้วเปลี่ยนรหัสแอปธนาคาร อีเมล และ LINE\n\nOnTumMai ตรวจหาแอปควบคุมเครื่องและแอปปลอมให้ได้', 'ตรวจแอปในเครื่อง'),
  ];

  // titles above the rows
  const titles = [[ROW[0], 'เปิดแอป → ตรวจข้อความ → ผลการตรวจ'], [ROW[1], 'ประวัติ · ตั้งค่า · ป้องกันสายโทร · ตั้งค่าการฟังสายทีละขั้น'], [ROW[2], 'ตรวจก่อนโอนเงิน (4 ขั้น) · เตือนเต็มจอเมื่อเจอสายมิจฉาชีพ'], [ROW[3], 'ใหม่: เตือนก่อนโอนเงิน · ตรวจแอปในเครื่อง · ตรวจ SMS/LINE อัตโนมัติ · สรุปรายสัปดาห์ให้ลูกหลาน'], [ROW[4], 'ใหม่: โดนหลอกแล้ว ทำอย่างไร (7 ขั้น)']];
  for (const [y, t] of titles) { const tx = await text(t, 'headS', V.on); tx.name = 'Row title'; tx.x = 0; tx.y = y - 70; }
  const note = await text('กด ▶ Present แล้วเลือก Flow: 1 เปิดแอป · 2 ตรวจก่อนโอนเงิน · 3 ตั้งค่าป้องกันสายโทร · 4 สายมิจฉาชีพ · 5 เตือนก่อนโอนเงิน · 6 ตรวจแอป · 7 โดนหลอกแล้ว · 8 ข้อความอันตราย · 9 สรุปรายสัปดาห์  |  ปุ่ม แถว แท็บ สวิตช์ และชิปกดได้จริง · หน้าโหลดไปหน้าหลักเอง · กำลังตรวจไปหน้าผลเอง · เตือนเต็มจอวางสายเองใน 4 วินาที', 'bodyL', V.onV, 2811);
  note.name = 'How to present'; note.x = 0; note.y = -140;
}

// ------------------------------------------------------------------ 7. prototype
async function wire(page) {
  const ease = { type: 'EASE_OUT' };
  const T = {
    push: { type: 'SLIDE_IN', direction: 'LEFT', matchLayers: false, easing: ease, duration: 0.3 },
    pop: { type: 'SLIDE_OUT', direction: 'RIGHT', matchLayers: false, easing: ease, duration: 0.25 },
    up: { type: 'MOVE_IN', direction: 'TOP', matchLayers: false, easing: ease, duration: 0.3 },
    down: { type: 'MOVE_OUT', direction: 'BOTTOM', matchLayers: false, easing: ease, duration: 0.3 },
    fade: { type: 'DISSOLVE', easing: ease, duration: 0.2 },
    smart: { type: 'SMART_ANIMATE', easing: { type: 'EASE_IN_AND_OUT' }, duration: 0.35 },
  };
  const go = (frame, t) => ({ type: 'NODE', destinationId: frame.id, navigation: 'NAVIGATE', transition: t || T.push, preserveScrollPosition: false });
  const click = a => [{ trigger: { type: 'ON_CLICK' }, actions: [a] }];
  const after = (sec, a) => [{ trigger: { type: 'AFTER_TIMEOUT', timeout: sec }, actions: [a] }];
  const BACK = { type: 'BACK' };
  let n = 0;
  async function on(node, reactions) { if (!node) return; await node.setReactionsAsync(reactions); n++; }
  const part = (screenFrame, name) => { const bar = screenFrame.findOne(x => x.name === 'AppBar'); return bar && bar.findOne(x => x.name === name); };

  await on(S.splash, after(1.2, go(S.home, T.fade)));
  await on(S.analyzing, after(1.5, go(S.danger, T.fade)));
  await on(S.alert.a, after(4, go(S.hung.a, T.smart)));
  await on(HOT.gear, click(go(S.settings, T.fade)));
  await on(HOT.type, click(go(S.check))); await on(HOT.mic, click(go(S.check)));
  await on(HOT.rowLink, click(go(S.check))); await on(HOT.rowPhone, click(go(S.check)));
  await on(HOT.rowTx, click(go(S.tx[0].s))); await on(HOT.rowGuard, click(go(S.guard)));
  await on(HOT.rowCare, click(go(S.settings, T.fade))); await on(HOT.seeAll, click(go(S.history, T.fade))); await on(HOT.recent, click(go(S.danger)));
  for (const [bar, map] of [[HOT.homeTabs, { History: S.history, Settings: S.settings }], [HOT.historyTabs, { Home: S.home, Settings: S.settings }], [HOT.settingsTabs, { Home: S.home, History: S.history }]])
    for (const [k, dest] of Object.entries(map)) await on(tabItem(bar, k), click(go(dest, T.fade)));
  await on(part(S.check, 'Back'), click(BACK)); await on(HOT.analyze, click(go(S.analyzing, T.fade)));
  for (const s of [S.danger, S.safe]) { await on(part(s, 'Back'), click(BACK)); await on(part(s, 'Action'), click(go(S.home, T.pop))); }
  await on(HOT.againD, click(go(S.home, T.pop))); await on(HOT.againS, click(go(S.home, T.pop)));
  await on(HOT.histDanger, click(go(S.danger))); await on(HOT.histSafe, click(go(S.safe)));
  await on(HOT.setGuard, click(go(S.guard)));
  await on(part(S.guard, 'Back'), click(BACK)); await on(HOT.pair, click(go(S.w1, T.up)));
  await on(HOT.w1.close, click(go(S.guard, T.down))); await on(HOT.w1.next, click(go(S.w2, T.smart)));
  await on(HOT.w2.close, click(go(S.guard, T.down))); await on(HOT.w2.back, click(go(S.w1, T.smart))); await on(HOT.w2.next, click(go(S.guard, T.fade)));
  const tx = S.tx;
  await on(part(tx[0].s, 'Back'), click(BACK));
  for (let i = 0; i < 4; i++) {
    if (i > 0) { await on(tx[i].back, click(go(tx[i - 1].s, T.smart))); await on(part(tx[i].s, 'Back'), click(go(S.home, T.pop))); }
    await on(tx[i].next, click(i < 3 ? go(tx[i + 1].s, T.smart) : go(S.analyzing, T.fade)));
  }
  await on(S.alert.hang, click(go(S.hung.a, T.smart))); await on(S.alert.keep, click(go(S.home, T.fade))); await on(S.alert.close, click(go(S.home, T.fade)));
  await on(S.hung.close, click(go(S.home, T.fade))); await on(S.hung.done, click(go(S.home, T.fade)));
  // new features
  await on(HOT.rowApps, click(go(S.appsFound.s))); await on(part(S.appsFound.s, 'Back'), click(BACK)); await on(part(S.appsClean.s, 'Back'), click(BACK));
  await on(S.appsFound.again, click(go(S.appsClean.s, T.smart))); await on(S.appsClean.again, click(go(S.appsFound.s, T.smart)));
  const G = S.guide;
  await on(HOT.rowScammed, click(go(G[0].w, T.up))); await on(HOT.resScammed, click(go(G[0].w, T.up)));
  for (let i = 0; i < G.length; i++) {
    await on(G[i].close, click(go(S.home, T.down)));
    if (G[i].back) await on(G[i].back, click(go(G[i - 1].w, T.smart)));
    await on(G[i].next, click(i < G.length - 1 ? go(G[i + 1].w, T.smart) : go(S.home, T.down)));
  }
  await on(G[6].act, click(go(S.appsFound.s)));
  for (const t of [S.transfer, S.transferSoft]) { await on(t.leave, click(go(S.home, T.fade))); await on(t.go, click(go(S.home, T.fade))); }
  await on(HOT.msgNotif, click(go(S.danger, T.up)));
  page.flowStartingPoints = [
    { nodeId: S.splash.id, name: '1 · เปิดแอป → ตรวจข้อความ' },
    { nodeId: tx[0].s.id, name: '2 · ตรวจก่อนโอนเงิน' },
    { nodeId: S.guard.id, name: '3 · ตั้งค่าป้องกันสายโทร' },
    { nodeId: S.alert.a.id, name: '4 · สายมิจฉาชีพ (เตือนเต็มจอ)' },
    { nodeId: S.transfer.a.id, name: '5 · เตือนก่อนโอนเงิน (เปิดแอปธนาคารหลังสายมิจฉาชีพ)' },
    { nodeId: S.appsFound.s.id, name: '6 · ตรวจแอปในเครื่อง' },
    { nodeId: G[0].w.id, name: '7 · โดนหลอกแล้ว ทำอย่างไร' },
    { nodeId: S.msgLock.id, name: '8 · ข้อความอันตรายเข้ามา (ตรวจ SMS/LINE อัตโนมัติ)' },
    { nodeId: S.weekly.id, name: '9 · สรุปรายสัปดาห์ (มือถือลูกหลาน)' },
  ];
  return n;
}

// ------------------------------------------------------------------ 8. foundations page
async function foundations(x, y) {
  const root = al('VERTICAL', 'Foundations', 40); pad(root, 48); root.cornerRadius = 24; root.fills = [WHITE]; root.x = x; root.y = y;
  root.appendChild(await text('OnTumMai · Foundations', 'display', V.on));
  root.appendChild(await text('สีและตัวอักษรตรงกับโค้ดแอป (ui/theme/Color.kt, Type.kt) · ฟอนต์ IBM Plex Sans Thai · สีความเสี่ยงใช้บอกระดับความเสี่ยงเท่านั้น', 'bodyL', V.onV));
  const cols = await figma.variables.getLocalVariableCollectionsAsync(); const col = cols.find(c => c.name === 'OnTumMai / Color');
  const vars = []; for (const id of col.variableIds) vars.push(await figma.variables.getVariableByIdAsync(id));
  for (const [title, pred] of [['Brand & surfaces', n => n.indexOf('/') < 0], ['Risk (ใช้บอกความเสี่ยงเท่านั้น)', n => n.indexOf('risk/') === 0], ['Scam alert & logo', n => n.indexOf('alert/') === 0 || n.indexOf('brand/') === 0]]) {
    root.appendChild(await text(title, 'titleL', V.on));
    const g = al('HORIZONTAL', title, 16); g.layoutWrap = 'WRAP'; g.counterAxisSpacing = 20; g.primaryAxisSizingMode = 'FIXED'; g.resize(1100, 10);
    for (const v of vars.filter(v => pred(v.name))) {
      const cell = al('VERTICAL', v.name, 6); const sw = figma.createRectangle(); sw.resize(120, 72); sw.cornerRadius = 14; sw.fills = [paint(v)]; sw.strokes = [{ type: 'SOLID', color: hex('#E5E7EB') }]; sw.strokeWeight = 1; cell.appendChild(sw);
      const val = v.valuesByMode[Object.keys(v.valuesByMode)[0]];
      cell.appendChild(await text(v.name, 'labelS', V.on)); cell.appendChild(await text('#' + [val.r, val.g, val.b].map(c => Math.round(c * 255).toString(16).padStart(2, '0')).join('').toUpperCase(), 'bodyS', V.onV));
      g.appendChild(cell);
    }
    root.appendChild(g);
  }
  root.appendChild(await text('Typography', 'titleL', V.on));
  const ramp = al('VERTICAL', 'Type ramp', 14);
  for (const st of Object.values(TS)) {
    const r = al('HORIZONTAL', st.name, 24); r.counterAxisAlignItems = 'CENTER';
    const meta = await text(st.name + '\n' + st.fontSize + '/' + Math.round(st.lineHeight.value) + ' · ' + st.fontName.style, 'labelS', V.onV, 200); r.appendChild(meta);
    const sample = figma.createText(); await sample.setTextStyleIdAsync(st.id); sample.characters = 'หยุด! สายนี้คือมิจฉาชีพ OnTumMai 1441'; sample.fills = [paint(V.on)]; r.appendChild(sample);
    ramp.appendChild(r);
  }
  root.appendChild(ramp);
}

// ------------------------------------------------------------------ main
(async () => {
  try {
    for (const s of ['Bold', 'SemiBold', 'Medium', 'Regular']) await figma.loadFontAsync({ family: FONT, style: s });
  } catch (e) {
    figma.closePlugin('ไม่พบฟอนต์ IBM Plex Sans Thai — เปิดใน Figma ที่ต่ออินเทอร์เน็ต แล้วลองใหม่'); return;
  }
  try {
    const pages = await setupPages();
    await createTokens();
    // components (on their page, or to the right of the screens when pages are limited)
    await setPage(pages.components);
    const baseX = pages.shared ? 3200 : 0;
    const { right } = createIcons(baseX, 0);
    let x = await createComponentsA(right + 80);
    await createComponentsB(x);
    // screens
    await setPage(pages.screens);
    await buildScreens();
    const links = await wire(pages.screens);
    // foundations
    await setPage(pages.foundations);
    await foundations(pages.shared ? 3200 : 0, pages.shared ? 2600 : 0);
    await setPage(pages.screens);
    figma.viewport.scrollAndZoomIntoView(pages.screens.children.filter(n => n.type === 'FRAME'));
    figma.closePlugin('OnTumMai: สร้างเสร็จแล้ว — 30 หน้าจอ, ' + links + ' interaction, 9 flow (กด ▶ Present)');
  } catch (e) {
    figma.closePlugin('OnTumMai: หยุดทำงาน — ' + (e && e.message ? e.message : e));
  }
})();
