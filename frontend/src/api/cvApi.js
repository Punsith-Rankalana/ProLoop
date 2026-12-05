import client from './client'

function filenameFrom(disposition) {
  const m = /filename\*=UTF-8''([^;]+)|filename="?([^";]+)"?/i.exec(disposition || '')
  return decodeURIComponent(m?.[1] || m?.[2] || '') || 'cv'
}

/**
 * CVs are private: the browser cannot open them with a plain link because the Bearer token must be sent.
 * `path` is the API path returned by the backend, for example "/cv/me" or "/cv/application/<id>".
 * PDFs open in a new tab; other files download.
 */
export async function openCv(path) {
  const tab = window.open('about:blank', '_blank') // opened now so the click is not treated as a popup
  try {
    const res = await client.get(path, { responseType: 'blob' })
    const type = res.headers['content-type'] || 'application/octet-stream'
    const url = URL.createObjectURL(new Blob([res.data], { type }))
    if (type.startsWith('application/pdf') && tab) {
      tab.location.href = url
    } else {
      tab?.close()
      const a = document.createElement('a')
      a.href = url
      a.download = filenameFrom(res.headers['content-disposition'])
      document.body.appendChild(a)
      a.click()
      a.remove()
    }
    setTimeout(() => URL.revokeObjectURL(url), 60000)
  } catch (e) {
    tab?.close()
    throw e
  }
}


// ── CV versions (seeker). A version is never edited: a change creates the next one. ──
export const listCvVersions = () => client.get('/cv/versions')
export const getCvVersion = (id) => client.get(`/cv/versions/${id}`)
export const createBuilderCv = (data = {}) => client.post('/cv/versions/builder', data)   // { label?, summary? }
export const uploadCvVersion = (file) => {
  const form = new FormData()
  form.append('file', file)
  return client.post('/cv/versions/upload', form)
}
