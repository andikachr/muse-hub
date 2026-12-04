const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('museMulti', {
  add: () => ipcRenderer.invoke('accounts:add'),
  remove: (id) => ipcRenderer.invoke('accounts:remove', id),
  removeWithConfirm: (id) => ipcRenderer.invoke('accounts:remove-confirm', id),
  rename: (id, name) => ipcRenderer.invoke('accounts:rename', id, name),
  switchTo: (id) => ipcRenderer.invoke('accounts:switch', id),
  loadAll: () => ipcRenderer.invoke('accounts:load-all'),
  reorder: (ids) => ipcRenderer.invoke('accounts:reorder', ids),
  nav: (action) => ipcRenderer.invoke('nav', action),
  contextMenu: (id) => ipcRenderer.send('accounts:context-menu', id),
  pickAvatar: (id) => ipcRenderer.invoke('accounts:pick-avatar', id),
  toggleMute: (id) => ipcRenderer.invoke('accounts:toggle-mute', id),
  openExternal: (id) => ipcRenderer.invoke('accounts:open-external', id),
  setDarkMode: (on) => ipcRenderer.invoke('prefs:set-dark', on),
  setLang: (next) => ipcRenderer.invoke('prefs:set-lang', next),
  setBusy: (on) => ipcRenderer.send('ui:busy', on),
  setBadge: (pngDataUrl) => ipcRenderer.send('badge:set', pngDataUrl),
  refreshTokens: () => ipcRenderer.invoke('tokens:refresh'),
  sendRoom: (text, selected) => ipcRenderer.invoke('room:send', { text, selected }),
  cancelRoomSend: () => ipcRenderer.invoke('room:cancel'),
  clearRoom: () => ipcRenderer.invoke('room:clear'),
  openUrl: (url) => ipcRenderer.invoke('app:open-url', url),
  checkUpdate: () => ipcRenderer.invoke('update:check'),
  openUpdate: () => ipcRenderer.invoke('update:open'),
  onState: (cb) => ipcRenderer.on('state', (_e, state) => cb(state)),
  onRenameRequest: (cb) => ipcRenderer.on('accounts:rename-request', (_e, id) => cb(id))
});
