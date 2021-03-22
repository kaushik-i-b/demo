import { fetchWrapper } from './helper';
const url = process.env.REACT_APP_API_URL;

const baseUrl = url+`/api/demotenants`;
const postUrl = url+`/api/demotenant`;
const graphUrl ='https://graph.microsoft.com/beta/me/photo/$value';

export const userService = {
    getAll,
    getProfile,
    create,
    reset,
    delete: _delete
};

function getAll(){
    return fetchWrapper.get(baseUrl);
}

function getProfile() {
    return fetchWrapper.graph(`${graphUrl}`);
}

function create(params: { tenant: string; MMRServiceAdmin: string; Site_Lead: string; Site_Technician: string; }) {
    let req ={
        "tenantId": params.tenant,
        "users": [
            {
                "upn": params.MMRServiceAdmin,
                "role":  0,
            },
            {
                "upn": params.Site_Lead,
                "role":  1,
            },
            {
                "upn": params.Site_Technician,
                "role":  2,
            }
        ]
    }
    return fetchWrapper.post(postUrl, req);
}

function reset(id: any) {
    return fetchWrapper.put(`${postUrl}/${id}`);
}

// prefixed with underscored because delete is a reserved word in javascript
function _delete(id: any) {
    return fetchWrapper.delete(`${baseUrl}/${id}`);
}
