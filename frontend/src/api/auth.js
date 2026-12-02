import { get, post, put } from './request'

/** API-01 注册 */
export const register = (data) => post('/api/auth/register', data)

/** API-02 登录 */
export const login = (payload) => post('/api/auth/login', payload)

/** API-03 当前用户 + 权限点 */
export const fetchMe = () => get('/api/auth/me', undefined, { silent: true })

/** API-04 修改密码 */
export const changePassword = (data) => put('/api/auth/password', data)

/** API-05 修改资料 */
export const updateProfile = (data) => put('/api/users/me', data)

/** API-06 我的捐赠 */
export const fetchMyDonations = (params) => get('/api/users/me/donations', params)
