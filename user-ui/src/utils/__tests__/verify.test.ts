import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'
import { compile, createSSRApp } from 'vue'
import { parse } from 'vue/compiler-sfc'
import { renderToString } from 'vue/server-renderer'

// 保留真实模板的状态分支，子组件只检查收到的属性。
function compilePage(name: string) {
  const page = readFileSync(new URL(`../../pages/${name}/index.vue`, import.meta.url), 'utf8')
  return compile(parse(page).descriptor.template!.content, { isCustomElement: () => true })
}

const renderVerify = compilePage('verify')
const renderProfile = compilePage('profile')

for (const status of ['registered', 'rejected', 'pending', 'verified']) {
  test(`实名认证 ${status} 的身份证号输入与更正提示`, async () => {
    const app = createSSRApp({
      render: renderVerify,
      data: () => ({
        status,
        profile: {},
        form: {},
        COMMITMENT: [],
        loading: false,
        handleSubmit() {},
        isRealName() {},
        isIdCard() {}
      })
    })
    const html = await renderToString(app)
    if (status === 'registered' || status === 'rejected') {
      assert.match(html, /name="idCard"/)
      assert.match(html, /驳回后[^。"]*可更正身份证号/)
      assert.match(html, /审核中[^。"]*通过后[^。"]*不能修改/)
    } else {
      assert.doesNotMatch(html, /name="idCard"/)
      assert.match(html, status === 'pending' ? /资料审核中/ : /已完成实名认证/)
    }
  })
  test(`个人中心 ${status} 的所在地显示`, async () => {
    const renderCity = (city: string) => renderToString(createSSRApp({
      render: renderProfile,
      data: () => ({
        profile: { authStatus: status, city },
        initial: '', authStatusText: '', needVerify: false,
        maskMobile: () => '', handleLogout() {}
      })
    }))
    const html = await renderCity('苏州')
    if (status === 'verified') {
      assert.match(html, /title="所在地" value="苏州"/)
      assert.match(await renderCity(''), /title="所在地" value="—"/)
    } else {
      assert.doesNotMatch(html, /所在地|苏州/)
    }
  })
}
