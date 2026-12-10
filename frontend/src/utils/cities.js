/** 内置演示城市：坐标为 GCJ-02，与商户数据保持一致 */
export const cities = [
  { name: '北京', x: 116.397428, y: 39.909230 },
  { name: '上海', x: 121.473701, y: 31.230416 },
  { name: '广州', x: 113.264385, y: 23.129112 },
  { name: '深圳', x: 114.057868, y: 22.543099 },
  { name: '成都', x: 104.066541, y: 30.572269 },
  { name: '杭州', x: 120.155070, y: 30.274085 },
  { name: '武汉', x: 114.305393, y: 30.593099 },
  { name: '南京', x: 118.796877, y: 32.060255 },
  { name: '西安', x: 108.939621, y: 34.343147 },
  { name: '重庆', x: 106.551556, y: 29.563761 },
  { name: '长沙', x: 112.938744, y: 28.228590 },
  { name: '厦门', x: 118.089425, y: 24.479882 }
]

export const defaultCity = cities[5]

export function findCity(name) {
  return cities.find((c) => c.name === name) || defaultCity
}

export function formatCoord(n) {
  return Number(n || 0).toFixed(6)
}
